package com.hongguo.player

import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.OfflineCacheManager
import com.hongguo.player.network.BugReporter
import com.hongguo.player.network.HongguoApi
import com.hongguo.player.network.NetworkRouter
import com.hongguo.player.ui.PlayerScreen
import com.hongguo.player.ui.SearchScreen
import com.hongguo.player.ui.SettingsScreen
import kotlinx.coroutines.delay

enum class MainTab {
    HOME,
    DISCOVER,
    MINE,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.parseColor("#0D0D10")

        val insetsController = WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val config = AppConfig(applicationContext)
        val api = HongguoApi(config)
        val networkRouter = NetworkRouter(applicationContext, config, api)
        val bugReporter = BugReporter(applicationContext, config, api)
        val offlineCache = OfflineCacheManager(applicationContext, config, api)

        bugReporter.installCrashHandler()

        val harmonyColorScheme = darkColorScheme(
            primary = Color(0xFF0A59F7),
            onPrimary = Color.White,
            primaryContainer = Color(0xFF1A3A7A),
            onPrimaryContainer = Color.White,
            secondary = Color(0xFFFF3B5C),
            onSecondary = Color.White,
            background = Color(0xFF000000),
            onBackground = Color.White,
            surface = Color(0xFF18181C),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF24242A),
            onSurfaceVariant = Color(0xFF9898A4),
        )

        setContent {
            MaterialTheme(colorScheme = harmonyColorScheme) {
                DisposableEffect(Unit) {
                    networkRouter.startMonitor()
                    onDispose {
                        networkRouter.stopMonitor()
                    }
                }

                LaunchedEffect(Unit) {
                    networkRouter.evaluateAndApply()
                    bugReporter.flushPendingAsync()
                    if (config.syncAuthToken.isNotEmpty()) {
                        api.syncAllWithServer()
                    }
                }

                var currentTab by remember { mutableStateOf(MainTab.HOME) }
                var refreshTrigger by remember { mutableIntStateOf(0) }

                val initialLastPlayed = remember { config.getLastPlayed() }
                var activeDrama by remember { mutableStateOf(initialLastPlayed?.toDramaItem()) }
                var activeEpisodeIndex by remember { mutableIntStateOf(initialLastPlayed?.episodeIndex ?: 0) }
                var activePositionMs by remember { mutableLongStateOf(initialLastPlayed?.positionMs ?: 0L) }
                var homeInitError by remember { mutableStateOf<String?>(null) }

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

                LaunchedEffect(currentTab) {
                    insetsController.show(WindowInsetsCompat.Type.statusBars())
                }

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
                        lp.screenBrightness = (sysNorm * 1.25f + 0.08f).coerceIn(0.25f, 1.0f)
                    } else {
                        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                    window.attributes = lp
                }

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
                                homeInitError = "暂无推荐短剧，请前往剧库或设置"
                            }
                        }.onFailure { err ->
                            homeInitError = err.message ?: "无法连接服务器，请检查网络与服务器设置"
                            bugReporter.reportErrorAsync("home_init", homeInitError ?: "home init failed", err)
                        }
                    }
                }

                val navBg = if (currentTab == MainTab.HOME) Color(0xFF0A0A0D) else Color(0xFF121216)

                Scaffold(
                    containerColor = Color.Black,
                    bottomBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(navBg)
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF22222A))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HongguoBottomTab(
                                    label = "剧场",
                                    selected = currentTab == MainTab.HOME,
                                    selectedIcon = Icons.Filled.PlayCircle,
                                    unselectedIcon = Icons.Outlined.PlayCircle,
                                    accentColor = Color(0xFFFF3B5C),
                                    onClick = {
                                        activeDrama?.let { d ->
                                            config.getDramaProgress(d.id)?.let { saved ->
                                                activeEpisodeIndex = saved.episodeIndex
                                                activePositionMs = saved.positionMs
                                            }
                                        }
                                        currentTab = MainTab.HOME
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                HongguoBottomTab(
                                    label = "剧库",
                                    selected = currentTab == MainTab.DISCOVER,
                                    selectedIcon = Icons.Filled.Explore,
                                    unselectedIcon = Icons.Outlined.Explore,
                                    accentColor = Color(0xFFFF3B5C),
                                    onClick = { currentTab = MainTab.DISCOVER },
                                    modifier = Modifier.weight(1f)
                                )
                                HongguoBottomTab(
                                    label = "我的",
                                    selected = currentTab == MainTab.MINE,
                                    selectedIcon = Icons.Filled.Person,
                                    unselectedIcon = Icons.Outlined.Person,
                                    accentColor = Color(0xFF0A59F7),
                                    onClick = { currentTab = MainTab.MINE },
                                    modifier = Modifier.weight(1f)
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
                                        bugReporter = bugReporter,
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
                                        Text(homeInitError!!, color = Color.White, fontSize = 14.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { refreshTrigger++ },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3B5C))
                                            ) {
                                                Text("重试")
                                            }
                                            Button(
                                                onClick = { currentTab = MainTab.MINE },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A59F7))
                                            ) {
                                                Text("前往设置")
                                            }
                                        }
                                    }
                                } else {
                                    CircularProgressIndicator(
                                        color = Color(0xFFFF3B5C),
                                        modifier = Modifier.align(Alignment.Center)
                                    )
                                }
                            }

                            MainTab.DISCOVER -> {
                                SearchScreen(
                                    config = config,
                                    api = api,
                                    bugReporter = bugReporter,
                                    refreshTrigger = refreshTrigger,
                                    onOpenDrama = { drama ->
                                        val saved = config.getDramaProgress(drama.id)
                                        activeDrama = drama
                                        activeEpisodeIndex = saved?.episodeIndex ?: 0
                                        activePositionMs = saved?.positionMs ?: 0L
                                        currentTab = MainTab.HOME
                                    },
                                    onGoSettings = { currentTab = MainTab.MINE },
                                    onSourceChanged = { refreshTrigger++ }
                                )
                            }

                            MainTab.MINE -> {
                                SettingsScreen(
                                    config = config,
                                    api = api,
                                    networkRouter = networkRouter,
                                    bugReporter = bugReporter,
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

@androidx.compose.runtime.Composable
private fun HongguoBottomTab(
    label: String,
    selected: Boolean,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = if (selected) accentColor else Color(0xFF8A8A96),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else Color(0xFF8A8A96)
        )
    }
}
