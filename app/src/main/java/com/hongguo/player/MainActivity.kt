package com.hongguo.player

import android.app.Activity
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.OfflineCacheManager
import com.hongguo.player.network.HongguoApi
import com.hongguo.player.network.WireGuardManager
import com.hongguo.player.ui.PlayerScreen
import com.hongguo.player.ui.SearchScreen
import com.hongguo.player.ui.SettingsScreen
import kotlinx.coroutines.delay

enum class MainTab {
    HOME,
    SEARCH,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pure black status bar & dark navigation bar
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.parseColor("#121212")

        val insetsController = WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val config = AppConfig(applicationContext)
        val api = HongguoApi(config)
        val wgManager = WireGuardManager(applicationContext, config, api)
        val offlineCache = OfflineCacheManager(applicationContext, config, api)

        val harmonyColorScheme = darkColorScheme(
            primary = Color(0xFF0A59F7),
            onPrimary = Color.White,
            primaryContainer = Color(0xFF1A3A7A),
            onPrimaryContainer = Color.White,
            background = Color(0xFF0B0B0E),
            onBackground = Color.White,
            surface = Color(0xFF16161B),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF22222A),
            onSurfaceVariant = Color(0xFFA0A0AC),
        )

        setContent {
            MaterialTheme(colorScheme = harmonyColorScheme) {
                val vpnPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { res ->
                    if (res.resultCode == Activity.RESULT_OK) {
                        wgManager.evaluateAsync()
                    }
                }

                DisposableEffect(Unit) {
                    wgManager.startNetworkMonitor()
                    onDispose {
                        wgManager.stopNetworkMonitor()
                    }
                }

                LaunchedEffect(Unit) {
                    if (config.proxyEnabled) {
                        wgManager.evaluateAndApply()
                    }
                    if (config.syncAuthToken.isNotEmpty()) {
                        api.syncAllWithServer()
                    }
                }

                LaunchedEffect(wgManager.needsVpnPermission) {
                    if (wgManager.needsVpnPermission) {
                        wgManager.prepareVpnIntent()?.let { intent ->
                            vpnPermissionLauncher.launch(intent)
                        }
                    }
                }
                var currentTab by remember { mutableStateOf(MainTab.HOME) }
                var refreshTrigger by remember { mutableIntStateOf(0) }

                val initialLastPlayed = remember { config.getLastPlayed() }
                var activeDrama by remember { mutableStateOf(initialLastPlayed?.toDramaItem()) }
                var activeEpisodeIndex by remember { mutableIntStateOf(initialLastPlayed?.episodeIndex ?: 0) }
                var activePositionMs by remember { mutableLongStateOf(initialLastPlayed?.positionMs ?: 0L) }
                var homeInitError by remember { mutableStateOf<String?>(null) }

                // Countdown timer state (seconds remaining, null = disabled)
                var countdownSeconds by remember { mutableStateOf<Int?>(null) }

                LaunchedEffect(countdownSeconds) {
                    val sec = countdownSeconds ?: return@LaunchedEffect
                    if (sec <= 0) {
                        finishAndRemoveTask()
                        return@LaunchedEffect
                    }
                    delay(1000L)
                    countdownSeconds = sec - 1
                }

                // Keep status bar visible on all tabs so top-left time and pull-down menu remain accessible
                LaunchedEffect(currentTab) {
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                }

                // Follow system brightness dynamically + boost video brightness on HOME tab
                var brightnessTick by remember { mutableIntStateOf(0) }
                DisposableEffect(Unit) {
                    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            brightnessTick++
                        }
                    }
                    contentResolver.registerContentObserver(
                        Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                        false,
                        observer
                    )
                    onDispose {
                        contentResolver.unregisterContentObserver(observer)
                    }
                }

                LaunchedEffect(currentTab, brightnessTick) {
                    val lp = window.attributes
                    if (currentTab == MainTab.HOME) {
                        val sysInt = try {
                            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
                        } catch (_: Exception) {
                            128
                        }
                        val sysNorm = (sysInt / 255f).coerceIn(0.05f, 1.0f)
                        // Boost video brightness moderately while staying responsive to phone brightness
                        lp.screenBrightness = (sysNorm * 1.25f + 0.08f).coerceIn(0.25f, 1.0f)
                    } else {
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                    window.attributes = lp
                }

                // Load first recommended drama if no watch history exists
                LaunchedEffect(activeDrama, refreshTrigger) {
                    if (activeDrama == null) {
                        homeInitError = null
                        api.fetchHome(1).onSuccess { resp ->
                            val first = resp.items.firstOrNull()
                            if (first != null) {
                                activeDrama = first
                                activeEpisodeIndex = 0
                                activePositionMs = 0L
                            } else {
                                homeInitError = "暂无推荐剧集，请前往搜索页或设置页"
                            }
                        }.onFailure { err ->
                            homeInitError = err.message ?: "无法连接服务器，请检查设置"
                        }
                    }
                }

                Scaffold(
                    containerColor = Color.Black,
                    bottomBar = {
                        Column(modifier = Modifier.background(Color(0xFF121216)).navigationBarsPadding()) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF22222A))
                            NavigationBar(
                                containerColor = Color(0xFF121216),
                                contentColor = Color.White,
                                modifier = Modifier.height(54.dp)
                            ) {
                                NavigationBarItem(
                                    selected = currentTab == MainTab.HOME,
                                    onClick = {
                                        activeDrama?.let { d ->
                                            config.getDramaProgress(d.id)?.let { saved ->
                                                activeEpisodeIndex = saved.episodeIndex
                                                activePositionMs = saved.positionMs
                                            }
                                        }
                                        currentTab = MainTab.HOME
                                    },
                                    icon = {
                                        Icon(
                                            Icons.Default.Home,
                                            contentDescription = "首页",
                                            modifier = Modifier.size(25.dp)
                                        )
                                    },
                                    alwaysShowLabel = false,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        unselectedIconColor = Color(0xFF777782),
                                        indicatorColor = Color(0xFF242836)
                                    )
                                )
                                NavigationBarItem(
                                    selected = currentTab == MainTab.SEARCH,
                                    onClick = { currentTab = MainTab.SEARCH },
                                    icon = {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = "搜索",
                                            modifier = Modifier.size(25.dp)
                                        )
                                    },
                                    alwaysShowLabel = false,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        unselectedIconColor = Color(0xFF777782),
                                        indicatorColor = Color(0xFF242836)
                                    )
                                )
                                NavigationBarItem(
                                    selected = currentTab == MainTab.SETTINGS,
                                    onClick = { currentTab = MainTab.SETTINGS },
                                    icon = {
                                        Icon(
                                            Icons.Default.Settings,
                                            contentDescription = "设置",
                                            modifier = Modifier.size(25.dp)
                                        )
                                    },
                                    alwaysShowLabel = false,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        unselectedIconColor = Color(0xFF777782),
                                        indicatorColor = Color(0xFF242836)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .statusBarsPadding()
                            .padding(bottom = innerPadding.calculateBottomPadding())
                    ) {
                        when (currentTab) {
                            MainTab.HOME -> {
                                val drama = activeDrama
                                if (drama != null) {
                                    PlayerScreen(
                                        drama = drama,
                                        initialEpisodeIndex = activeEpisodeIndex,
                                        initialPositionMs = activePositionMs,
                                        isTabActive = true,
                                        countdownSeconds = countdownSeconds,
                                        onSetCountdownMinutes = { mins ->
                                            countdownSeconds = if (mins <= 0) null else mins * 60
                                        },
                                        config = config,
                                        api = api,
                                        offlineCache = offlineCache,
                                        onSourceChanged = {
                                            activeDrama = null
                                            activeEpisodeIndex = 0
                                            activePositionMs = 0L
                                            refreshTrigger++
                                        },
                                    )
                                } else if (homeInitError != null) {
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(homeInitError!!, color = Color.White)
                                        Button(onClick = { currentTab = MainTab.SETTINGS }) {
                                            Text("前往设置服务器")
                                        }
                                    }
                                } else {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            }

                            MainTab.SEARCH -> {
                                SearchScreen(
                                    config = config,
                                    api = api,
                                    refreshTrigger = refreshTrigger,
                                    onOpenDrama = { drama ->
                                        val saved = config.getDramaProgress(drama.id)
                                        activeDrama = drama
                                        activeEpisodeIndex = saved?.episodeIndex ?: 0
                                        activePositionMs = saved?.positionMs ?: 0L
                                        currentTab = MainTab.HOME
                                    },
                                    onGoSettings = { currentTab = MainTab.SETTINGS },
                                    onSourceChanged = { refreshTrigger++ }
                                )
                            }

                            MainTab.SETTINGS -> {
                                SettingsScreen(
                                    config = config,
                                    api = api,
                                    wgManager = wgManager,
                                    offlineCache = offlineCache,
                                    onOpenDrama = { drama ->
                                        val saved = config.getDramaProgress(drama.id)
                                        activeDrama = drama
                                        activeEpisodeIndex = saved?.episodeIndex ?: 0
                                        activePositionMs = saved?.positionMs ?: 0L
                                        currentTab = MainTab.HOME
                                    },
                                    onResumeHistory = { history ->
                                        activeDrama = history.toDramaItem()
                                        activeEpisodeIndex = history.episodeIndex
                                        activePositionMs = history.positionMs
                                        currentTab = MainTab.HOME
                                    },
                                    onSaved = {
                                        refreshTrigger++
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
