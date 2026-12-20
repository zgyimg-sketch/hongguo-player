package com.hongguo.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.DramaItem
import com.hongguo.player.data.OfflineCacheManager
import com.hongguo.player.data.WatchHistoryItem
import com.hongguo.player.network.BugReporter
import com.hongguo.player.network.HongguoApi
import com.hongguo.player.network.NetworkRouter
import kotlinx.coroutines.launch

private enum class SettingsSubPage {
    MAIN,
    NETWORK,
    SERVER,
    BUG_REPORT,
}

private val HarmonyBg = Color(0xFF000000)
private val HarmonyCard = Color(0xFF18181C)
private val HarmonyDivider = Color(0xFF26262D)
private val HarmonyBlue = Color(0xFF0A59F7)
private val HarmonySubtext = Color(0xFF8E8E98)
private val DopamineCoral = Color(0xFFFF3B5C)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: AppConfig,
    api: HongguoApi,
    networkRouter: NetworkRouter,
    bugReporter: BugReporter,
    offlineCache: OfflineCacheManager,
    onOpenDrama: (DramaItem) -> Unit,
    onResumeHistory: (WatchHistoryItem) -> Unit,
    onSaved: () -> Unit,
) {
    var subPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
    BackHandler(enabled = subPage != SettingsSubPage.MAIN) {
        subPage = SettingsSubPage.MAIN
    }

    when (subPage) {
        SettingsSubPage.MAIN -> {
            SettingsMainPage(
                config = config,
                api = api,
                networkRouter = networkRouter,
                bugReporter = bugReporter,
                offlineCache = offlineCache,
                onOpenDrama = onOpenDrama,
                onResumeHistory = onResumeHistory,
                onNavigateNetwork = { subPage = SettingsSubPage.NETWORK },
                onNavigateServer = { subPage = SettingsSubPage.SERVER },
                onNavigateBugReport = { subPage = SettingsSubPage.BUG_REPORT },
            )
        }

        SettingsSubPage.NETWORK -> {
            NetworkRouteSubPage(
                config = config,
                networkRouter = networkRouter,
                onBack = { subPage = SettingsSubPage.MAIN },
                onSaved = onSaved,
            )
        }

        SettingsSubPage.SERVER -> {
            ServerSettingsSubPage(
                config = config,
                api = api,
                networkRouter = networkRouter,
                onBack = { subPage = SettingsSubPage.MAIN },
                onSaved = onSaved,
            )
        }

        SettingsSubPage.BUG_REPORT -> {
            BugReportSubPage(
                config = config,
                bugReporter = bugReporter,
                onBack = { subPage = SettingsSubPage.MAIN },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMainPage(
    config: AppConfig,
    api: HongguoApi,
    networkRouter: NetworkRouter,
    bugReporter: BugReporter,
    offlineCache: OfflineCacheManager,
    onOpenDrama: (DramaItem) -> Unit,
    onResumeHistory: (WatchHistoryItem) -> Unit,
    onNavigateNetwork: () -> Unit,
    onNavigateServer: () -> Unit,
    onNavigateBugReport: () -> Unit,
) {
    var preferredQuality by remember { mutableStateOf(config.preferredQuality) }
    var stopOnBackground by remember { mutableStateOf(config.stopOnBackground) }
    var watchHistory by remember { mutableStateOf(config.getWatchHistory()) }
    var favorites by remember { mutableStateOf(config.getFavorites()) }
    var cachedEpisodes by remember { mutableStateOf(offlineCache.cachedEpisodes.values.toList()) }
    var cachedTotalBytes by remember { mutableStateOf(offlineCache.totalCacheSizeBytes()) }

    var syncUser by remember { mutableStateOf(config.syncUsername) }
    var syncToken by remember { mutableStateOf(config.syncAuthToken) }
    var syncStatus by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }

    var showAuthSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showCacheSheet by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (config.syncAuthToken.isNotEmpty()) {
            api.syncAllWithServer().onSuccess {
                watchHistory = config.getWatchHistory()
                favorites = config.getFavorites()
            }
        }
    }

    val qualityDisplay = when (preferredQuality) {
        "1080p" -> "1080p 超清"
        "720p" -> "720p 高清"
        "540p" -> "540p 标清"
        else -> "自动选择"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // HarmonyOS Large Title Header
        Text(
            text = "我的",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
        )

        // HarmonyOS Profile & Cloud Sync Card
        Surface(
            color = HarmonyCard,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (syncToken.isEmpty()) showAuthSheet = true
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(DopamineCoral, Color(0xFF6C5CE7))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (syncToken.isNotEmpty()) syncUser.ifBlank { "多巴胺账号" } else "登录多巴胺云同步",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = syncStatus ?: if (syncToken.isNotEmpty()) {
                                "浏览记录与收藏跨设备自动同步"
                            } else {
                                "登录后跨设备同步观看进度与收藏"
                            },
                            color = HarmonySubtext,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (syncToken.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = Color(0xFF242838),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable(enabled = !syncing) {
                                syncing = true
                                scope.launch {
                                    api.syncAllWithServer().onSuccess { msg ->
                                        syncStatus = msg
                                        watchHistory = config.getWatchHistory()
                                        favorites = config.getFavorites()
                                    }.onFailure {
                                        syncStatus = "同步失败：${it.message}"
                                    }
                                    syncing = false
                                }
                            }
                        ) {
                            Text(
                                text = if (syncing) "同步中" else "同步",
                                color = Color(0xFF6BA5FF),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            color = Color(0xFF282024),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable {
                                config.syncAuthToken = ""
                                config.syncUsername = ""
                                syncToken = ""
                                syncUser = ""
                                syncStatus = null
                            }
                        ) {
                            Text(
                                text = "退出",
                                color = Color(0xFFFF8A8A),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = HarmonySubtext
                    )
                }
            }
        }

        // Watch History Strip
        if (watchHistory.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = Color(0xFF6BA5FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "最近观看",
                            color = HarmonySubtext,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "清空",
                        color = HarmonySubtext,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            config.clearWatchHistory()
                            watchHistory = emptyList()
                        }
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(watchHistory, key = { it.dramaId }) { item ->
                        MiniDramaCard(
                            title = item.title,
                            badge = item.episodeName,
                            coverUrl = item.cover,
                            onClick = { onResumeHistory(item) }
                        )
                    }
                }
            }
        }

        // Favorites Strip
        if (favorites.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = null,
                        tint = DopamineCoral,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "我的收藏 (${favorites.size})",
                        color = HarmonySubtext,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(favorites, key = { it.id }) { drama ->
                        MiniDramaCard(
                            title = drama.title,
                            badge = drama.remarks.ifBlank { "已收藏" },
                            coverUrl = drama.cover,
                            onClick = { onOpenDrama(drama) }
                        )
                    }
                }
            }
        }

        // Group 1: Playback & Offline
        HarmonySectionHeader("播放与离线")
        HarmonyCardGroup {
            HarmonySwitchRow(
                icon = Icons.Default.PauseCircle,
                iconBg = Color(0xFF1F3A68),
                iconTint = Color(0xFF6BA5FF),
                title = "切入后台暂停播放",
                subtitle = "返回桌面或切换应用时自动暂停",
                checked = stopOnBackground,
                onCheckedChange = {
                    stopOnBackground = it
                    config.stopOnBackground = it
                }
            )
            HarmonyInsetDivider()
            HarmonyNavRow(
                icon = Icons.Default.HighQuality,
                iconBg = Color(0xFF2C2358),
                iconTint = Color(0xFFA78BFA),
                title = "默认播放画质",
                trailingText = qualityDisplay,
                onClick = { showQualitySheet = true }
            )
            HarmonyInsetDivider()
            HarmonyNavRow(
                icon = Icons.Default.DownloadDone,
                iconBg = Color(0xFF163D2B),
                iconTint = Color(0xFF4ADE80),
                title = "离线缓存管理",
                trailingText = if (cachedEpisodes.isEmpty()) "0 集" else "${cachedEpisodes.size} 集 · ${formatBytes(cachedTotalBytes)}",
                onClick = {
                    cachedEpisodes = offlineCache.cachedEpisodes.values.toList()
                    cachedTotalBytes = offlineCache.totalCacheSizeBytes()
                    showCacheSheet = true
                }
            )
        }

        // Group 2: Network & Server (HarmonyOS unified)
        HarmonySectionHeader("网络与服务")
        HarmonyCardGroup {
            HarmonyNavRow(
                icon = Icons.Default.Language,
                iconBg = Color(0xFF173B5E),
                iconTint = Color(0xFF38BDF8),
                title = "网络与智能分流",
                subtitle = "内网直连优先 · 外网自动走 FN Connect",
                trailingText = networkRouter.activeRouteLabel,
                onClick = onNavigateNetwork
            )
            HarmonyInsetDivider()
            HarmonyNavRow(
                icon = Icons.Default.Dns,
                iconBg = Color(0xFF282834),
                iconTint = Color(0xFFB4B4C6),
                title = "服务器连接设置",
                subtitle = config.buildBaseUrl().ifBlank { "未配置服务器地址" },
                onClick = onNavigateServer
            )
        }

        // Group 3: Feedback & Diagnostics
        HarmonySectionHeader("诊断与反馈")
        HarmonyCardGroup {
            val pending = bugReporter.getPendingCount()
            HarmonyNavRow(
                icon = Icons.Default.BugReport,
                iconBg = Color(0xFF421C24),
                iconTint = DopamineCoral,
                title = "问题反馈与 Bug 上报",
                subtitle = if (config.autoBugReportEnabled) "已开启自动异常收集，随版本更新修复" else "手动登记问题传回服务器",
                trailingText = if (pending > 0) "待传 $pending" else "",
                onClick = onNavigateBugReport
            )
        }

        Text(
            text = "多巴胺 v5.0.0 · 仅支持 H.264 / H.265 手机硬件解码",
            fontSize = 12.sp,
            color = Color(0xFF666672),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 6.dp, bottom = 16.dp)
        )
    }

    // Auth Modal Sheet
    if (showAuthSheet) {
        var username by remember { mutableStateOf(config.syncUsername) }
        var password by remember { mutableStateOf("") }
        var isRegister by remember { mutableStateOf(false) }
        var authMsg by remember { mutableStateOf<String?>(null) }
        var authBusy by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showAuthSheet = false },
            containerColor = HarmonyCard,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isRegister) "注册云同步账号" else "登录云同步账号",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                HarmonyTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = "用户名"
                )
                HarmonyTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    isPassword = true
                )
                authMsg?.let {
                    Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { isRegister = !isRegister },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isRegister) "已有账号？去登录" else "没有账号？去注册", fontSize = 13.sp)
                    }
                    Button(
                        enabled = !authBusy,
                        onClick = {
                            authBusy = true
                            authMsg = null
                            scope.launch {
                                val res = if (isRegister) api.authRegister(username, password)
                                else api.authLogin(username, password)
                                if (res.isSuccess) {
                                    syncUser = config.syncUsername
                                    syncToken = config.syncAuthToken
                                    showAuthSheet = false
                                    api.syncAllWithServer().onSuccess { msg ->
                                        syncStatus = msg
                                        watchHistory = config.getWatchHistory()
                                        favorites = config.getFavorites()
                                    }
                                } else {
                                    authMsg = res.exceptionOrNull()?.message ?: "操作失败"
                                }
                                authBusy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HarmonyBlue),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (authBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(if (isRegister) "注册并同步" else "登录并同步")
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // Quality Sheet
    if (showQualitySheet) {
        val options = listOf(
            "auto" to "自动选择（推荐）",
            "1080p" to "1080p 超清",
            "720p" to "720p 高清",
            "540p" to "540p 标清",
        )
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            containerColor = HarmonyCard,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("默认播放画质", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                options.forEach { (key, label) ->
                    val selected = preferredQuality == key
                    Surface(
                        color = if (selected) Color(0xFF1A2A4A) else Color(0xFF22222A),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                preferredQuality = key
                                config.preferredQuality = key
                                showQualitySheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = Color.White, fontSize = 15.sp)
                            if (selected) {
                                Text("当前", color = Color(0xFF6BA5FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // Offline Cache Sheet
    if (showCacheSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCacheSheet = false },
            containerColor = HarmonyCard,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "离线缓存 (${cachedEpisodes.size} 集 · ${formatBytes(cachedTotalBytes)})",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (cachedEpisodes.isNotEmpty()) {
                        Text(
                            text = "全部清空",
                            color = Color(0xFFFF8A8A),
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                offlineCache.clearAll()
                                cachedEpisodes = emptyList()
                                cachedTotalBytes = 0L
                            }
                        )
                    }
                }
                if (cachedEpisodes.isEmpty()) {
                    Text(
                        text = "暂无离线缓存剧集，可在播放页选集菜单中点击缓存",
                        color = HarmonySubtext,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    cachedEpisodes.take(15).forEach { ep ->
                        Surface(
                            color = Color(0xFF22222A),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${ep.dramaTitle} · ${ep.episodeName}",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatBytes(ep.fileSizeBytes),
                                        color = HarmonySubtext,
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        offlineCache.deleteCachedEpisode(ep.episodeId)
                                        cachedEpisodes = offlineCache.cachedEpisodes.values.toList()
                                        cachedTotalBytes = offlineCache.totalCacheSizeBytes()
                                    }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "删除", tint = HarmonySubtext)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun NetworkRouteSubPage(
    config: AppConfig,
    networkRouter: NetworkRouter,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    var smartEnabled by remember { mutableStateOf(config.smartRouteEnabled) }
    var fnUrl by remember { mutableStateOf(config.fnConnectUrl) }
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf(networkRouter.lastStatusMessage) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HarmonySubPageHeader(title = "网络与智能分流", onBack = onBack)

        HarmonyCardGroup {
            HarmonySwitchRow(
                icon = Icons.Default.Language,
                iconBg = Color(0xFF173B5E),
                iconTint = Color(0xFF38BDF8),
                title = "自动智能分流",
                subtitle = "局域网内优先直连，外出自动切换 FN Connect",
                checked = smartEnabled,
                onCheckedChange = {
                    smartEnabled = it
                    config.smartRouteEnabled = it
                }
            )
            HarmonyInsetDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("FN Connect 外网地址", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                HarmonyTextField(
                    value = fnUrl,
                    onValueChange = { fnUrl = it },
                    label = "例如 https://example.fnos.net/hongguo"
                )
            }
        }

        HarmonySectionHeader("当前通道状态")
        HarmonyCardGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = networkRouter.activeRouteLabel,
                    color = if (networkRouter.isUsingFnConnect) Color(0xFF38BDF8) else Color(0xFF4ADE80),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = statusText,
                    color = HarmonySubtext,
                    fontSize = 12.sp
                )
            }
        }

        Button(
            enabled = !checking,
            onClick = {
                config.smartRouteEnabled = smartEnabled
                config.fnConnectUrl = fnUrl
                checking = true
                scope.launch {
                    statusText = networkRouter.evaluateAndApply()
                    checking = false
                    onSaved()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = HarmonyBlue),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Text("保存并检测网络通道", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ServerSettingsSubPage(
    config: AppConfig,
    api: HongguoApi,
    networkRouter: NetworkRouter,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    var host by remember { mutableStateOf(config.serverHost) }
    var port by remember { mutableStateOf(config.serverPort) }
    var token by remember { mutableStateOf(config.token) }
    var showToken by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HarmonySubPageHeader(title = "服务器连接设置", onBack = onBack)

        HarmonyCardGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HarmonyTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = "内网服务器地址（如 http://192.168.1.100）"
                )
                HarmonyTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = "服务端口（如 8787）",
                    keyboardType = KeyboardType.Number
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("访问密码（TOKEN）", fontSize = 13.sp) },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = HarmonySubtext
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HarmonyBlue,
                        unfocusedBorderColor = Color(0xFF2E2E36),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = HarmonyBlue,
                        unfocusedLabelColor = HarmonySubtext,
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        testResult?.let { msg ->
            Surface(
                color = HarmonyCard,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = if (msg.startsWith("连接成功")) Color(0xFF4ADE80) else Color(0xFFFF8A8A),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                enabled = !testing,
                onClick = {
                    testing = true
                    testResult = null
                    scope.launch {
                        val res = api.testConnection(host, port, token)
                        testResult = res.fold(
                            onSuccess = { it },
                            onFailure = { "连接失败：${it.message}" }
                        )
                        testing = false
                    }
                },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("测试连接", fontSize = 14.sp)
                }
            }

            Button(
                onClick = {
                    config.serverHost = host
                    config.serverPort = port
                    config.token = token
                    networkRouter.evaluateAsync()
                    testResult = "已保存服务器配置"
                    onSaved()
                },
                colors = ButtonDefaults.buttonColors(containerColor = HarmonyBlue),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text("保存设置", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BugReportSubPage(
    config: AppConfig,
    bugReporter: BugReporter,
    onBack: () -> Unit,
) {
    var autoReport by remember { mutableStateOf(config.autoBugReportEnabled) }
    var selectedCategory by remember { mutableStateOf("playback") }
    var description by remember { mutableStateOf("") }
    var includeLogs by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var resultMsg by remember { mutableStateOf<String?>(null) }
    var lastSummary by remember { mutableStateOf(bugReporter.getLastManualSummary()) }
    val scope = rememberCoroutineScope()

    val categories = listOf(
        "playback" to "播放卡顿/失败",
        "episodes" to "剧集缺失/仅3集",
        "crash" to "闪退/报错",
        "ui" to "界面显示问题",
        "other" to "其他建议",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HarmonySubPageHeader(title = "问题反馈与 Bug 上报", onBack = onBack)

        HarmonyCardGroup {
            HarmonySwitchRow(
                icon = Icons.Default.CloudSync,
                iconBg = Color(0xFF1F3A68),
                iconTint = Color(0xFF6BA5FF),
                title = "自动收集崩溃与异常",
                subtitle = "遇到闪退或播放失败时自动传回你的服务器",
                checked = autoReport,
                onCheckedChange = {
                    autoReport = it
                    config.autoBugReportEnabled = it
                }
            )
        }

        HarmonySectionHeader("手动登记问题")
        HarmonyCardGroup {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("问题分类", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { (key, label) ->
                        val selected = selectedCategory == key
                        Surface(
                            color = if (selected) HarmonyBlue else Color(0xFF24242C),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.clickable { selectedCategory = key }
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("请描述遇到的问题或剧名/集数", fontSize = 13.sp) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HarmonyBlue,
                        unfocusedBorderColor = Color(0xFF2E2E36),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = HarmonyBlue,
                        unfocusedLabelColor = HarmonySubtext,
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("附带最近运行诊断日志", color = Color(0xFFD0D0DC), fontSize = 13.sp)
                    Switch(
                        checked = includeLogs,
                        onCheckedChange = { includeLogs = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = HarmonyBlue,
                            uncheckedThumbColor = Color(0xFFB0B0BC),
                            uncheckedTrackColor = Color(0xFF34343E),
                        )
                    )
                }
            }
        }

        resultMsg?.let { msg ->
            Surface(
                color = HarmonyCard,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = if (msg.startsWith("提交成功")) Color(0xFF4ADE80) else Color(0xFFFF8A8A),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        if (lastSummary.isNotBlank()) {
            Text(
                text = "最近登记：$lastSummary",
                color = HarmonySubtext,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        Button(
            enabled = !submitting && description.isNotBlank(),
            onClick = {
                submitting = true
                resultMsg = null
                scope.launch {
                    val res = bugReporter.submitManual(selectedCategory, description, includeLogs)
                    res.onSuccess { bugId ->
                        resultMsg = "提交成功（编号 $bugId），下次更新时将一并排查修复"
                        lastSummary = bugReporter.getLastManualSummary()
                        description = ""
                    }.onFailure {
                        resultMsg = "提交失败：${it.message ?: "请检查服务器连接"}"
                    }
                    submitting = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = HarmonyBlue),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            if (submitting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Text("提交 Bug 记录到服务器", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun HarmonySubPageHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = Color.White
            )
        }
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun HarmonySectionHeader(text: String) {
    Text(
        text = text,
        color = HarmonySubtext,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 8.dp, bottom = 0.dp)
    )
}

@Composable
private fun HarmonyCardGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = HarmonyCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun HarmonyInsetDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = HarmonyDivider,
        modifier = Modifier.padding(start = 60.dp, end = 16.dp)
    )
}

@Composable
private fun HarmonyNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String = "",
    trailingText: String = "",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = HarmonySubtext,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingText.isNotBlank()) {
            Text(
                text = trailingText,
                color = HarmonySubtext,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF5A5A66),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HarmonySwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = HarmonySubtext, fontSize = 12.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = HarmonyBlue,
                uncheckedThumbColor = Color(0xFFB0B0BC),
                uncheckedTrackColor = Color(0xFF34343E),
            )
        )
    }
}

@Composable
private fun HarmonyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = HarmonyBlue,
            unfocusedBorderColor = Color(0xFF2E2E36),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = HarmonyBlue,
            unfocusedLabelColor = HarmonySubtext,
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun MiniDramaCard(
    title: String,
    badge: String,
    coverUrl: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF22222A))
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                color = Color(0x99000000),
                shape = RoundedCornerShape(topEnd = 6.dp),
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = title,
            color = Color(0xFFE4E4EC),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1fKB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1fMB", mb)
    return String.format("%.2fGB", mb / 1024.0)
}
