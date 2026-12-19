package com.hongguo.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.hongguo.player.network.HongguoApi
import com.hongguo.player.network.WireGuardManager
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.launch

private enum class SettingsSubPage {
    MAIN,
    NETWORK,
    SERVER,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: AppConfig,
    api: HongguoApi,
    wgManager: WireGuardManager,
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
                wgManager = wgManager,
                offlineCache = offlineCache,
                onOpenDrama = onOpenDrama,
                onResumeHistory = onResumeHistory,
                onNavigateNetwork = { subPage = SettingsSubPage.NETWORK },
                onNavigateServer = { subPage = SettingsSubPage.SERVER },
            )
        }

        SettingsSubPage.NETWORK -> {
            NetworkProxySubPage(
                config = config,
                wgManager = wgManager,
                onBack = { subPage = SettingsSubPage.MAIN },
            )
        }

        SettingsSubPage.SERVER -> {
            ServerSettingsSubPage(
                config = config,
                api = api,
                onBack = { subPage = SettingsSubPage.MAIN },
                onSaved = onSaved,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMainPage(
    config: AppConfig,
    api: HongguoApi,
    wgManager: WireGuardManager,
    offlineCache: OfflineCacheManager,
    onOpenDrama: (DramaItem) -> Unit,
    onResumeHistory: (WatchHistoryItem) -> Unit,
    onNavigateNetwork: () -> Unit,
    onNavigateServer: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var favorites by remember { mutableStateOf(config.getFavorites()) }
    var historyList by remember { mutableStateOf(config.getWatchHistory()) }

    var syncUsername by remember { mutableStateOf(config.syncUsername) }
    var syncToken by remember { mutableStateOf(config.syncAuthToken) }
    var syncing by remember { mutableStateOf(false) }
    var syncStatusMsg by remember { mutableStateOf<String?>(null) }
    var showAuthSheet by remember { mutableStateOf(false) }

    LaunchedEffect(syncToken) {
        if (syncToken.isNotEmpty()) {
            syncing = true
            api.syncAllWithServer().onSuccess { msg ->
                historyList = config.getWatchHistory()
                favorites = config.getFavorites()
                syncStatusMsg = msg
            }.onFailure { err ->
                syncStatusMsg = "同步失败：${err.message ?: "请检查网络"}"
            }
            syncing = false
        }
    }

    val cachedDramas = offlineCache.getCachedDramas()
    val totalCacheBytes = offlineCache.totalCacheSizeBytes()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ---- 1. 云端账号同步模块 ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "多设备云同步",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (syncToken.isNotEmpty()) {
                    Text(
                        text = "退出账号",
                        fontSize = 12.sp,
                        color = Color(0xFFFF8787),
                        modifier = Modifier.clickable {
                            scope.launch {
                                api.authLogout()
                                syncToken = ""
                                syncUsername = ""
                                syncStatusMsg = "已退出云同步账号"
                            }
                        }
                    )
                }
            }

            Surface(
                color = Color(0xFF18181C),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (syncToken.isNotEmpty()) Color(0xFF8CE99A) else Color(0xFFAAAAAA),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (syncToken.isNotEmpty()) "已登录：$syncUsername" else "未登录同步账号",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = syncStatusMsg ?: if (syncToken.isNotEmpty()) {
                                "浏览记录与收藏自动同步到服务端"
                            } else {
                                "登录后可在不同手机/网页间同步浏览记录与收藏"
                            },
                            color = Color(0xFFAAAAAA),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (syncToken.isNotEmpty()) {
                        OutlinedButton(
                            enabled = !syncing,
                            onClick = {
                                scope.launch {
                                    syncing = true
                                    api.syncAllWithServer().onSuccess { msg ->
                                        historyList = config.getWatchHistory()
                                        favorites = config.getFavorites()
                                        syncStatusMsg = msg
                                    }.onFailure { err ->
                                        syncStatusMsg = "同步失败：${err.message ?: "网络异常"}"
                                    }
                                    syncing = false
                                }
                            }
                        ) {
                            if (syncing) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text("立即同步", fontSize = 12.sp)
                            }
                        }
                    } else {
                        Button(onClick = { showAuthSheet = true }) {
                            Text("登录/注册", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        // ---- 2. 浏览记录模块 ----
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "浏览记录（点击继续播放）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (historyList.isNotEmpty()) {
                    Text(
                        text = "清空",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            config.clearWatchHistory()
                            historyList = emptyList()
                            if (syncToken.isNotEmpty()) {
                                scope.launch { api.clearRemoteHistory() }
                            }
                        }
                    )
                }
            }

            if (historyList.isEmpty()) {
                Text(
                    text = "暂无观看记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(historyList, key = { it.dramaId }) { item ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clickable { onResumeHistory(item) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E1E1E))
                            ) {
                                AsyncImage(
                                    model = item.cover,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Color(0xDD000000))
                                            )
                                        )
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "${item.episodeName} · ${formatShortMs(item.positionMs)}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        // ---- 3. 收藏模块 ----
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF3B5C),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "我的收藏（${favorites.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (favorites.isEmpty()) {
                Text(
                    text = "暂无收藏剧集，看剧时双击画面或点右侧爱心即可收藏",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(favorites, key = { it.id }) { drama ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clickable { onOpenDrama(drama) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E1E1E))
                            ) {
                                AsyncImage(
                                    model = drama.cover,
                                    contentDescription = drama.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = {
                                        val added = config.toggleFavorite(drama)
                                        favorites = config.getFavorites()
                                        if (syncToken.isNotEmpty() && !added) {
                                            scope.launch { api.removeRemoteFavorite(drama.id) }
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x88000000))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "取消收藏",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                if (drama.remarks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color(0x99000000))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = drama.remarks,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                text = drama.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        // ---- 4. 离线缓存模块 ----
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        tint = Color(0xFF74C0FC),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "离线缓存（${formatBytes(totalCacheBytes)}）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (cachedDramas.isNotEmpty()) {
                    Text(
                        text = "清空缓存",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { offlineCache.clearAll() }
                    )
                }
            }

            if (cachedDramas.isEmpty()) {
                Text(
                    text = "暂无离线缓存，可在播放页「选集 -> 缓存剧集」下载到本地离线观看",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(cachedDramas, key = { it.first.id }) { (drama, eps) ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clickable { onOpenDrama(drama) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E1E1E))
                            ) {
                                AsyncImage(
                                    model = drama.cover,
                                    contentDescription = drama.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { offlineCache.deleteCachedDrama(drama.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x88000000))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "删除缓存",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color(0xAA000000))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "已缓存 ${eps.size} 集",
                                        color = Color(0xFF74C0FC),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = drama.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

        // ---- 5. 下级设置菜单入口 ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "系统设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            SettingsMenuRow(
                icon = Icons.Default.Shield,
                iconTint = if (wgManager.tunnelState == Tunnel.State.UP ||
                    wgManager.statusText.contains("FN Connect")
                ) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                title = "代理与网络模式",
                subtitle = "${networkModeLabel(config.proxyNetworkMode)} · ${wgManager.statusText}",
                onClick = onNavigateNetwork,
            )

            SettingsMenuRow(
                icon = Icons.Default.Settings,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "服务器连接设置",
                subtitle = config.buildBaseUrl(),
                onClick = onNavigateServer,
            )

            Text(
                text = "红果短剧 v4.1.2 · 仅支持 H.264 / H.265 手机硬件解码",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showAuthSheet) {
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var isRegister by remember { mutableStateOf(false) }
        var authBusy by remember { mutableStateOf(false) }
        var authErr by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(onDismissRequest = { showAuthSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isRegister) "注册云同步账号" else "登录云同步账号",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("用户名（3-20 位字母/数字/中文）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码（6-64 位）") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (authErr != null) {
                    Text(authErr!!, color = Color(0xFFFF8787), fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRegister) "已有账号？去登录" else "没有账号？去注册",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            isRegister = !isRegister
                            authErr = null
                        }
                    )
                    Button(
                        enabled = !authBusy && username.isNotBlank() && password.length >= 6,
                        onClick = {
                            scope.launch {
                                authBusy = true
                                authErr = null
                                val res = if (isRegister) {
                                    api.authRegister(username, password)
                                } else {
                                    api.authLogin(username, password)
                                }
                                authBusy = false
                                res.onSuccess { uname ->
                                    syncUsername = uname
                                    syncToken = config.syncAuthToken
                                    showAuthSheet = false
                                }.onFailure { err ->
                                    authErr = err.message ?: "操作失败"
                                }
                            }
                        }
                    ) {
                        if (authBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (isRegister) "注册并同步" else "登录并同步")
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        color = Color(0xFF18181C),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = subtitle,
                        color = Color(0xFFAAAAAA),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color(0xFF888888),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SubPageHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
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
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun NetworkProxySubPage(
    config: AppConfig,
    wgManager: WireGuardManager,
    onBack: () -> Unit,
) {
    var proxyEnabled by remember { mutableStateOf(config.proxyEnabled) }
    var editMode by remember { mutableStateOf(config.proxyNetworkMode) }
    var fnConnectUrl by remember { mutableStateOf(config.fnConnectUrl) }
    var wgPriv by remember { mutableStateOf(config.wgPrivateKey) }
    var wgAddr by remember { mutableStateOf(config.wgAddress) }
    var wgDns by remember { mutableStateOf(config.wgDns) }
    var wgPub by remember { mutableStateOf(config.wgPeerPublicKey) }
    var wgPsk by remember { mutableStateOf(config.wgPresharedKey) }
    var wgEp by remember { mutableStateOf(config.wgEndpoint) }
    var wgAllowed by remember { mutableStateOf(config.wgAllowedIps) }
    var wgKa by remember { mutableStateOf(config.wgPersistentKeepalive) }
    var confImportText by remember { mutableStateOf("") }
    var importMsg by remember { mutableStateOf<String?>(null) }
    var showImportBox by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubPageHeader(title = "代理与网络模式", onBack = onBack)
        HorizontalDivider()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = Color(0xFF18181C),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("启用外网代理 / 智能切换", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = wgManager.statusText,
                            color = Color(0xFF8CE99A),
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = proxyEnabled,
                        onCheckedChange = { checked ->
                            proxyEnabled = checked
                            config.proxyEnabled = checked
                            wgManager.evaluateAsync()
                        }
                    )
                }
            }

            Text("网络模式", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            val modes = listOf(
                Triple("smart_fnconnect", "智能分流（内网直连 / 外网 FN Connect）", "内网可达直连；外网优先走 FN Connect，不可达时回退 WireGuard"),
                Triple("smart", "智能分流（内网直连 / 外网 WireGuard）", "内网能正常访问时不经过代理，外网自动启用 WireGuard"),
                Triple("always_wg", "全局 WireGuard 代理", "开启后始终通过 WireGuard 隧道访问"),
                Triple("direct", "仅直连", "始终直连，不经过任何代理")
            )
            modes.forEach { (key, title, desc) ->
                val selected = editMode == key
                Surface(
                    color = if (selected) Color(0xFF2D2D2D) else Color(0xFF1A1A1A),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editMode = key }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { editMode = key })
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(desc, color = Color(0xFFAAAAAA), fontSize = 12.sp)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = fnConnectUrl,
                onValueChange = { fnConnectUrl = it },
                label = { Text("FN Connect 外网地址（如 https://your-nas.fnos.net/hongguo）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("WireGuard 节点参数", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (showImportBox) "收起导入" else "粘贴 .conf 导入",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { showImportBox = !showImportBox }
                )
            }

            if (showImportBox) {
                OutlinedTextField(
                    value = confImportText,
                    onValueChange = { confImportText = it },
                    label = { Text("粘贴 WireGuard .conf 配置内容") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (config.importWgConfText(confImportText)) {
                            wgPriv = config.wgPrivateKey
                            wgAddr = config.wgAddress
                            wgDns = config.wgDns
                            wgPub = config.wgPeerPublicKey
                            wgPsk = config.wgPresharedKey
                            wgEp = config.wgEndpoint
                            wgAllowed = config.wgAllowedIps
                            wgKa = config.wgPersistentKeepalive
                            importMsg = "导入成功，请点击下方保存并应用"
                            showImportBox = false
                        } else {
                            importMsg = "配置格式无效（需包含 PrivateKey、PublicKey、Endpoint）"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("解析并填充")
                }
            }

            if (importMsg != null) {
                Text(importMsg!!, fontSize = 12.sp, color = Color(0xFF8CE99A))
            }

            OutlinedTextField(
                value = wgPriv,
                onValueChange = { wgPriv = it },
                label = { Text("本地私钥 (PrivateKey)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgAddr,
                onValueChange = { wgAddr = it },
                label = { Text("本地虚拟 IP (Address，如 10.8.0.2/24)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgDns,
                onValueChange = { wgDns = it },
                label = { Text("DNS（可选，如 223.5.5.5）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgPub,
                onValueChange = { wgPub = it },
                label = { Text("服务端公钥 (Peer PublicKey)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgPsk,
                onValueChange = { wgPsk = it },
                label = { Text("预共享密钥 (PresharedKey，可选)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgEp,
                onValueChange = { wgEp = it },
                label = { Text("服务器地址与端口 (Endpoint，如 xxx.com:51820)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgAllowed,
                onValueChange = { wgAllowed = it },
                label = { Text("允许网段 (AllowedIPs，如 192.168.1.0/24)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = wgKa,
                onValueChange = { wgKa = it.filter { ch -> ch.isDigit() } },
                label = { Text("心跳间隔 (PersistentKeepalive，默认 25)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    config.proxyNetworkMode = editMode
                    config.fnConnectUrl = fnConnectUrl
                    config.wgPrivateKey = wgPriv
                    config.wgAddress = wgAddr
                    config.wgDns = wgDns
                    config.wgPeerPublicKey = wgPub
                    config.wgPresharedKey = wgPsk
                    config.wgEndpoint = wgEp
                    config.wgAllowedIps = wgAllowed
                    config.wgPersistentKeepalive = wgKa
                    wgManager.evaluateAsync()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存并立即应用")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ServerSettingsSubPage(
    config: AppConfig,
    api: HongguoApi,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    var host by remember { mutableStateOf(config.serverHost) }
    var port by remember { mutableStateOf(config.serverPort) }
    var token by remember { mutableStateOf(config.token) }
    var showToken by remember { mutableStateOf(false) }

    var testing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusSuccess by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubPageHeader(title = "服务器连接设置", onBack = onBack)
        HorizontalDivider()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("服务器地址（IP 或域名）") },
                placeholder = { Text("http://192.168.1.100") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                label = { Text("端口号（HTTPS 默认留空）") },
                placeholder = { Text("8787") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("访问密码（TOKEN）") },
                placeholder = { Text("输入服务端的 TOKEN 密码") },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showToken) "隐藏密码" else "显示密码",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        testing = true
                        statusMsg = null
                        scope.launch {
                            val res = api.testConnection(host, port, token)
                            testing = false
                            res.onSuccess {
                                statusSuccess = true
                                statusMsg = it
                            }.onFailure { err ->
                                statusSuccess = false
                                statusMsg = "连接失败：${err.message ?: "请检查地址/端口/密码"}"
                            }
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.weight(1f),
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    }
                    Text("测试连接")
                }

                Button(
                    onClick = {
                        config.serverHost = host
                        config.serverPort = port
                        config.token = token
                        statusSuccess = true
                        statusMsg = "配置已保存"
                        onSaved()
                    },
                    enabled = !testing,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存并生效")
                }
            }

            if (statusMsg != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (statusSuccess) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusMsg ?: "",
                        color = if (statusSuccess) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private fun networkModeLabel(mode: String): String = when (mode) {
    "smart_fnconnect" -> "智能分流（内网 / FN Connect）"
    "smart" -> "智能分流（内网 / WireGuard）"
    "always_wg" -> "全局 WireGuard 代理"
    "direct" -> "仅直连"
    else -> "智能分流"
}

private fun formatShortMs(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        "%.2f GB".format(mb / 1024.0)
    } else {
        "%.1f MB".format(mb)
    }
}
