package com.hongguo.player.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hongguo.player.data.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class NetworkRouter(
    private val context: Context,
    private val config: AppConfig,
    private val api: HongguoApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    var activeRouteLabel by mutableStateOf("内网直连")
        private set

    var lastStatusMessage by mutableStateOf("等待检测网络状态")
        private set

    var isUsingFnConnect by mutableStateOf(false)
        private set

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun startMonitor() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        if (networkCallback != null) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                evaluateAsync()
            }

            override fun onLost(network: Network) {
                evaluateAsync()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    fun stopMonitor() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkCallback?.let { cb ->
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
    }

    fun evaluateAsync() {
        scope.launch { evaluateAndApply() }
    }

    suspend fun evaluateAndApply(): String = withContext(Dispatchers.IO) {
        val lanUrl = config.buildBaseUrl()
        val fnUrl = config.fnConnectUrl.trim().trimEnd('/')

        if (!config.smartRouteEnabled || fnUrl.isBlank()) {
            api.activeOverrideBaseUrl = null
            isUsingFnConnect = false
            activeRouteLabel = "内网直连"
            lastStatusMessage = "当前使用内网直连 ($lanUrl)"
            return@withContext lastStatusMessage
        }

        val lanOk = isEndpointReachable(lanUrl)
        if (lanOk) {
            api.activeOverrideBaseUrl = null
            isUsingFnConnect = false
            activeRouteLabel = "内网直连"
            lastStatusMessage = "内网可达，已优先直连 ($lanUrl)"
            return@withContext lastStatusMessage
        }

        val fnOk = isEndpointReachable(fnUrl)
        if (fnOk) {
            api.activeOverrideBaseUrl = fnUrl
            isUsingFnConnect = true
            activeRouteLabel = "FN Connect 外网通道"
            lastStatusMessage = "已自动切换至 FN Connect ($fnUrl)"
            return@withContext lastStatusMessage
        }

        api.activeOverrideBaseUrl = fnUrl
        isUsingFnConnect = true
        activeRouteLabel = "FN Connect（尝试中）"
        lastStatusMessage = "内网与 FN Connect 均暂不可达，请检查网络或服务器地址"
        lastStatusMessage
    }

    private fun isEndpointReachable(baseUrl: String): Boolean {
        if (baseUrl.isBlank()) return false
        return try {
            val req = Request.Builder().url("$baseUrl/health").get().build()
            probeClient.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}
