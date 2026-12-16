package com.hongguo.player.network

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hongguo.player.data.AppConfig
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.TimeUnit

class WireGuardManager(
    context: Context,
    private val config: AppConfig,
    private val api: HongguoApi? = null,
) {
    private val appContext = context.applicationContext
    private val backend = GoBackend(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    var tunnelState by mutableStateOf(Tunnel.State.DOWN)
        private set
    var statusText by mutableStateOf(if (config.proxyEnabled) "待检测网络状态" else "代理模式已关闭（直连）")
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    var needsVpnPermission by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false)
        private set

    private val tunnel = object : Tunnel {
        override fun getName(): String = "hongguo_wg"

        override fun onStateChange(newState: Tunnel.State) {
            tunnelState = newState
        }
    }

    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun startNetworkMonitor() {
        if (networkCallback != null) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (config.proxyEnabled &&
                    (config.proxyNetworkMode == "smart" || config.proxyNetworkMode == "smart_fnconnect")
                ) {
                    evaluateAsync()
                }
            }

            override fun onLost(network: Network) {
                if (config.proxyEnabled &&
                    (config.proxyNetworkMode == "smart" || config.proxyNetworkMode == "smart_fnconnect")
                ) {
                    evaluateAsync()
                }
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        }
    }

    fun stopNetworkMonitor() {
        networkCallback?.let { cb ->
            runCatching { cm.unregisterNetworkCallback(cb) }
            networkCallback = null
        }
    }

    fun prepareVpnIntent(): Intent? = GoBackend.VpnService.prepare(appContext)

    fun evaluateAsync() {
        scope.launch {
            evaluateAndApply()
        }
    }

    suspend fun evaluateAndApply(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            isBusy = true
            lastError = null
            needsVpnPermission = false
            try {
                if (!config.proxyEnabled || config.proxyNetworkMode == "direct") {
                    api?.activeOverrideBaseUrl = null
                    bringDownInternal()
                    statusText = if (!config.proxyEnabled) {
                        "代理模式已关闭（直连）"
                    } else {
                        "仅直连模式（不经过代理）"
                    }
                    return@withLock
                }

                if (config.proxyNetworkMode == "smart_fnconnect") {
                    statusText = "正在检测内网直连..."
                    if (probeUrlDirect(config.buildBaseUrl())) {
                        api?.activeOverrideBaseUrl = null
                        bringDownInternal()
                        statusText = "内网直连正常 · 已跳过 FN Connect 与代理"
                        return@withLock
                    }
                    val fnUrl = config.fnConnectUrl.trim().trimEnd('/')
                    if (fnUrl.isNotBlank()) {
                        statusText = "内网不可达 · 正在连接 FN Connect..."
                        if (probeUrlDirect(fnUrl)) {
                            bringDownInternal()
                            api?.activeOverrideBaseUrl = fnUrl
                            statusText = "外网已切换 FN Connect 访问"
                            return@withLock
                        }
                    }
                    api?.activeOverrideBaseUrl = null
                    if (!config.isWgConfigured()) {
                        bringDownInternal()
                        statusText = "FN Connect 不可达，且未配置 WireGuard"
                        return@withLock
                    }
                } else if (config.proxyNetworkMode == "smart") {
                    api?.activeOverrideBaseUrl = null
                    statusText = "正在检测内网直连..."
                    if (probeUrlDirect(config.buildBaseUrl())) {
                        bringDownInternal()
                        statusText = "内网直连正常 · 已自动跳过代理"
                        return@withLock
                    }
                } else {
                    api?.activeOverrideBaseUrl = null
                }

                if (!config.isWgConfigured()) {
                    bringDownInternal()
                    statusText = "请先配置 WireGuard 节点参数"
                    return@withLock
                }

                val prepareIntent = GoBackend.VpnService.prepare(appContext)
                if (prepareIntent != null) {
                    needsVpnPermission = true
                    statusText = "请授予 VPN 权限以启用 WireGuard"
                    return@withLock
                }

                bringUpInternal()
                statusText = if (config.proxyNetworkMode == "smart") {
                    "内网不可达 · WireGuard 代理已连接"
                } else {
                    "WireGuard 代理已连接"
                }
            } catch (e: Exception) {
                lastError = e.message ?: "WireGuard 启动失败"
                statusText = "代理异常：${lastError}"
            } finally {
                isBusy = false
            }
        }
    }

    suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            isBusy = true
            try {
                bringDownInternal()
                statusText = "代理模式已关闭（直连）"
            } finally {
                isBusy = false
            }
        }
    }

    private fun bringUpInternal() {
        val wgText = config.buildWgConfigText()
        val parsed = Config.parse(BufferedReader(StringReader(wgText)))
        val current = runCatching { backend.getState(tunnel) }.getOrDefault(Tunnel.State.DOWN)
        if (current == Tunnel.State.UP) {
            // Re-apply in case config changed
            backend.setState(tunnel, Tunnel.State.DOWN, null)
        }
        backend.setState(tunnel, Tunnel.State.UP, parsed)
        tunnelState = Tunnel.State.UP
    }

    private fun bringDownInternal() {
        val current = runCatching { backend.getState(tunnel) }.getOrDefault(Tunnel.State.DOWN)
        if (current == Tunnel.State.UP) {
            backend.setState(tunnel, Tunnel.State.DOWN, null)
        }
        tunnelState = Tunnel.State.DOWN
    }

    /**
     * Probes a target base URL over a physical (non-VPN) network so we know
     * whether the intranet or FN Connect is directly reachable without WireGuard.
     */
    private fun probeUrlDirect(baseUrl: String): Boolean {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) return false
        val url = "$cleanBase/health"
        val physicalNet = findPhysicalNetwork()

        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(2000, TimeUnit.MILLISECONDS)
            .readTimeout(2000, TimeUnit.MILLISECONDS)
            .writeTimeout(2000, TimeUnit.MILLISECONDS)

        if (physicalNet != null) {
            clientBuilder.socketFactory(physicalNet.socketFactory)
        } else if (tunnelState == Tunnel.State.UP) {
            // Cannot bypass VPN if no non-VPN network is available
            return false
        }

        val reqBuilder = Request.Builder().url(url)
        if (config.token.isNotEmpty()) {
            reqBuilder.header("Authorization", "Bearer ${config.token}")
        }

        return runCatching {
            clientBuilder.build().newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body?.string() ?: ""
                body.contains("\"ok\":true") || body.contains("\"service\"")
            }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun findPhysicalNetwork(): Network? {
        for (net in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(net) ?: continue
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            ) {
                return net
            }
        }
        return null
    }
}
