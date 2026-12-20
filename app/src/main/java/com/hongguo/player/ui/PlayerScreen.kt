package com.hongguo.player.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.DramaDetail
import com.hongguo.player.data.DramaItem
import com.hongguo.player.data.EpisodeItem
import com.hongguo.player.data.OfflineCacheManager
import com.hongguo.player.data.PlayInfo
import com.hongguo.player.data.QualityOption
import com.hongguo.player.data.SourceItem
import com.hongguo.player.data.WatchHistoryItem
import com.hongguo.player.network.BugReporter
import com.hongguo.player.network.HongguoApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    drama: DramaItem,
    initialEpisodeIndex: Int,
    initialPositionMs: Long,
    isTabActive: Boolean,
    countdownSeconds: Int?,
    onSetCountdownMinutes: (Int) -> Unit,
    config: AppConfig,
    api: HongguoApi,
    offlineCache: OfflineCacheManager,
    bugReporter: BugReporter? = null,
    onSourceChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var detail by remember(drama.id) { mutableStateOf<DramaDetail?>(null) }
    var detailLoading by remember(drama.id) { mutableStateOf(true) }
    var detailError by remember(drama.id) { mutableStateOf<String?>(null) }

    var isFavorite by remember(drama.id) { mutableStateOf(config.isFavorite(drama.id)) }
    var selectedQualityKey by remember { mutableStateOf(config.preferredQuality) }
    var stopOnBackground by remember { mutableStateOf(config.stopOnBackground) }

    var showEpisodeSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showFunctionMenu by remember { mutableStateOf(false) }
    var showCountdownSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var sourcesList by remember { mutableStateOf<List<SourceItem>>(emptyList()) }
    var activeSourceId by remember { mutableStateOf("hongguo") }
    var sliderMinutes by remember { mutableFloatStateOf(15f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    val playInfoCache = remember(drama.id) { mutableStateMapOf<String, PlayInfo>() }
    val playedEpisodeIds = remember(drama.id) {
        mutableStateMapOf<String, Boolean>().apply {
            config.getPlayedEpisodeIds(drama.id).forEach { put(it, true) }
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isLongPressSpeed by remember { mutableStateOf(false) }
    var showHeartAnim by remember { mutableStateOf(false) }
    var unsupported266Msg by remember { mutableStateOf<String?>(null) }
    var playErrorMsg by remember { mutableStateOf<String?>(null) }
    var activeCodecLabel by remember { mutableStateOf("") }
    var currentOptions by remember { mutableStateOf<List<QualityOption>>(emptyList()) }

    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    var pendingSeekMs by remember(drama.id, initialEpisodeIndex, initialPositionMs) {
        mutableLongStateOf(initialPositionMs.coerceAtLeast(0L))
    }

    val exoPlayer = remember {
        val httpDataSourceFactory = OkHttpDataSource.Factory(api.client).apply {
            if (config.token.isNotEmpty()) {
                setDefaultRequestProperties(mapOf("Authorization" to "Bearer ${config.token}"))
            }
        }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_000, 2_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build().apply {
                playWhenReady = true
            }
    }

    var lastRemotePushMs by remember(drama.id) { mutableLongStateOf(0L) }

    fun persistCurrentProgress(epIndex: Int, episodesList: List<EpisodeItem>, forceSync: Boolean = false) {
        if (episodesList.isEmpty()) return
        val idx = epIndex.coerceIn(0, episodesList.lastIndex)
        val ep = episodesList[idx]
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val now = System.currentTimeMillis()
        val item = WatchHistoryItem(
            dramaId = drama.id,
            title = drama.title,
            cover = drama.cover,
            remarks = drama.remarks,
            episodeIndex = idx,
            episodeId = ep.id,
            episodeName = ep.name,
            positionMs = pos,
            durationMs = dur,
            updatedAt = now,
        )
        config.saveWatchProgress(item)
        if (config.syncAuthToken.isNotEmpty() && (forceSync || now - lastRemotePushMs >= 10_000L)) {
            lastRemotePushMs = now
            scope.launch { api.pushRemoteHistory(item) }
        }
    }

    val episodes = detail?.episodes ?: emptyList()
    val pagerState = rememberPagerState(
        initialPage = initialEpisodeIndex.coerceAtLeast(0),
        pageCount = { episodes.size.coerceAtLeast(1) }
    )

    // Keep screen awake while video is playing
    DisposableEffect(view, isPlaying, isTabActive, unsupported266Msg) {
        val shouldKeepOn = isTabActive && isPlaying && unsupported266Msg == null
        view.keepScreenOn = shouldKeepOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    // Stop playback on screen off (lock screen) and optionally on ON_STOP (return to desktop)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    val eps = detail?.episodes ?: emptyList()
                    if (eps.isNotEmpty()) {
                        persistCurrentProgress(pagerState.settledPage, eps)
                    }
                    exoPlayer.pause()
                }
            }
        }
        context.registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val eps = detail?.episodes ?: emptyList()
                if (eps.isNotEmpty()) {
                    persistCurrentProgress(pagerState.settledPage, eps)
                }
                if (config.stopOnBackground) {
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            runCatching { context.unregisterReceiver(screenOffReceiver) }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val eps = detail?.episodes ?: emptyList()
            if (eps.isNotEmpty()) {
                persistCurrentProgress(pagerState.settledPage, eps)
            }
            exoPlayer.release()
        }
    }

    var detailRetryTrigger by remember { mutableIntStateOf(0) }

    // Load drama detail & episodes (auto-retry if server returned truncated SSR fallback; offline fallback to cached detail)
    LaunchedEffect(drama.id, detailRetryTrigger) {
        detailLoading = true
        detailError = null
        var lastErr: Throwable? = null
        var fetched: DramaDetail? = null
        val delays = longArrayOf(600L, 1200L, 2000L)
        for (attempt in 0 until 4) {
            val res = api.fetchDetail(drama.id)
            if (res.isSuccess) {
                val d = res.getOrNull()!!
                fetched = d
                val looksTruncated = d.episodes.size <= 5 &&
                    d.episodes.any { it.id.startsWith("v1_") }
                if (!looksTruncated || attempt == 3) {
                    break
                }
                delay(delays[attempt])
            } else {
                lastErr = res.exceptionOrNull()
                if (attempt < 3) delay(delays[attempt])
            }
        }
        if (fetched != null) {
            config.saveCachedDramaDetail(fetched)
            detail = fetched
            detailLoading = false
        } else {
            val cached = config.getCachedDramaDetail(drama.id)
            if (cached != null) {
                detail = cached
                detailLoading = false
            } else {
                detailError = lastErr?.message ?: "加载剧集失败"
                detailLoading = false
                bugReporter?.reportErrorAsync(
                    category = "detail_load",
                    message = "加载剧集失败 (${drama.title} / ${drama.id}): ${detailError}",
                    throwable = lastErr,
                )
            }
        }
    }

    LaunchedEffect(drama.id, episodes.size, initialEpisodeIndex) {
        if (episodes.isNotEmpty()) {
            val target = initialEpisodeIndex.coerceIn(0, episodes.lastIndex)
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
    }

    LaunchedEffect(isTabActive) {
        if (!isTabActive) {
            if (episodes.isNotEmpty()) {
                persistCurrentProgress(pagerState.settledPage, episodes)
            }
            exoPlayer.pause()
        } else {
            if (unsupported266Msg == null && playErrorMsg == null && exoPlayer.mediaItemCount > 0) {
                exoPlayer.play()
            }
        }
    }

    DisposableEffect(exoPlayer, episodes.size) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    val nextPage = pagerState.currentPage + 1
                    if (nextPage < episodes.size) {
                        scope.launch { pagerState.animateScrollToPage(nextPage) }
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playErrorMsg = "播放出错：${error.errorCodeName}"
                isBuffering = false
                bugReporter?.reportErrorAsync(
                    category = "playback",
                    message = "播放失败 (${drama.title}): ${error.errorCodeName} - ${error.message ?: ""}",
                    throwable = error,
                )
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(exoPlayer, episodes, pagerState.settledPage, isTabActive) {
        var tick = 0
        while (true) {
            if (!isSeeking) {
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            if (isTabActive && episodes.isNotEmpty() && exoPlayer.isPlaying && tick % 8 == 0) {
                persistCurrentProgress(pagerState.settledPage, episodes)
            }
            tick++
            delay(250L)
        }
    }

    LaunchedEffect(showHeartAnim) {
        if (showHeartAnim) {
            delay(700L)
            showHeartAnim = false
        }
    }

    var reloadTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(drama.id, episodes, pagerState.settledPage, selectedQualityKey, reloadTrigger) {
        if (episodes.isEmpty()) return@LaunchedEffect
        val epIndex = pagerState.settledPage.coerceIn(0, episodes.lastIndex)
        val ep = episodes[epIndex]

        unsupported266Msg = null
        playErrorMsg = null
        isBuffering = true
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        val localCachedFile = offlineCache.getCachedFile(ep.id)
        if (localCachedFile != null) {
            activeCodecLabel = "离线已缓存 · 本地播放"
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(localCachedFile)))
            if (pendingSeekMs > 0L) {
                exoPlayer.seekTo(pendingSeekMs)
                pendingSeekMs = 0L
            }
            exoPlayer.prepare()
            exoPlayer.setPlaybackSpeed(playbackSpeed)
            exoPlayer.playWhenReady = isTabActive
        } else {
            val info = playInfoCache[ep.id] ?: run {
                val fetched = api.fetchPlayInfo(ep.id)
                fetched.getOrNull()?.also { playInfoCache[ep.id] = it }
            }

            if (info == null) {
                isBuffering = false
                playErrorMsg = "获取播放地址失败"
                return@LaunchedEffect
            }

            currentOptions = info.options
            val chosen = pickSupportedOption(info.options, selectedQualityKey)
            if (chosen == null) {
                val hasVvc = info.options.any { isVvc(it.codec) }
                isBuffering = false
                unsupported266Msg = if (hasVvc) {
                    "本视频为 266 格式，不支持播放"
                } else {
                    "暂无可用的硬件解码视频流"
                }
                activeCodecLabel = if (hasVvc) "H.266 (不支持)" else ""
            } else {
                val streamUrl = api.resolveStreamUrl(chosen.url)
                activeCodecLabel = "硬解 · ${chosen.codec.uppercase()} ${if (chosen.height > 0) "${chosen.height}P" else ""}".trim()
                exoPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
                if (pendingSeekMs > 0L) {
                    exoPlayer.seekTo(pendingSeekMs)
                    pendingSeekMs = 0L
                }
                exoPlayer.prepare()
                exoPlayer.setPlaybackSpeed(playbackSpeed)
                exoPlayer.playWhenReady = isTabActive
            }
        }

        playedEpisodeIds[ep.id] = true
        config.markEpisodePlayed(drama.id, ep.id)
        persistCurrentProgress(epIndex, episodes, forceSync = true)

        for (offset in 1..2) {
            val nextIndex = epIndex + offset
            if (nextIndex < episodes.size) {
                val nextId = episodes[nextIndex].id
                if (!playInfoCache.containsKey(nextId) && offlineCache.getCachedFile(nextId) == null) {
                    launch {
                        api.fetchPlayInfo(nextId).getOrNull()?.let { playInfoCache[nextId] = it }
                    }
                }
            }
        }
    }

    var pagerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            detailLoading -> {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            detailError != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = detailError ?: "加载失败",
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = { detailRetryTrigger++ }) {
                        Text("重新加载")
                    }
                }
            }
            episodes.isNotEmpty() -> {
                VerticalPager(
                    state = pagerState,
                    beyondBoundsPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { pagerSize = it }
                ) { pageIndex ->
                    val ep = episodes[pageIndex]
                    val isCurrent = pageIndex == pagerState.settledPage

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // Long press: Center region -> Function Menu; Left/Right edges -> 2.0x Speed
                            .pointerInput(isCurrent, pagerSize) {
                                if (!isCurrent) return@pointerInput
                                val touchSlop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startPos = down.position
                                    val startTime = System.currentTimeMillis()
                                    var longPressTriggered = false
                                    var triggeredSpeed = false

                                    while (true) {
                                        val elapsed = System.currentTimeMillis() - startTime
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            break
                                        }
                                        val dist = (change.position - startPos).getDistance()
                                        if (dist > touchSlop && !longPressTriggered) {
                                            break
                                        }
                                        if (!longPressTriggered && elapsed >= 380L) {
                                            longPressTriggered = true
                                            val w = pagerSize.width.toFloat().coerceAtLeast(1f)
                                            val h = pagerSize.height.toFloat().coerceAtLeast(1f)
                                            val inCenter = startPos.x in (w * 0.22f)..(w * 0.78f) &&
                                                startPos.y in (h * 0.20f)..(h * 0.80f)
                                            if (inCenter) {
                                                showFunctionMenu = true
                                            } else {
                                                triggeredSpeed = true
                                                isLongPressSpeed = true
                                                exoPlayer.setPlaybackSpeed(2.0f)
                                            }
                                        }
                                    }
                                    if (triggeredSpeed) {
                                        isLongPressSpeed = false
                                        exoPlayer.setPlaybackSpeed(playbackSpeed)
                                    }
                                }
                            }
                            .pointerInput(isCurrent, drama.id) {
                                if (!isCurrent) return@pointerInput
                                detectTapGestures(
                                    onTap = {
                                        if (unsupported266Msg == null) {
                                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                        }
                                    },
                                    onDoubleTap = {
                                        if (!isFavorite) {
                                            isFavorite = config.toggleFavorite(drama)
                                            if (config.syncAuthToken.isNotEmpty()) {
                                                scope.launch { api.addRemoteFavorite(drama) }
                                            }
                                        }
                                        showHeartAnim = true
                                    }
                                )
                            }
                    ) {
                        if (isCurrent && unsupported266Msg == null && playErrorMsg == null) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        keepScreenOn = true
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        player = exoPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== exoPlayer) {
                                        view.player = exoPlayer
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (isCurrent && isBuffering && unsupported266Msg == null) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        if (isCurrent && !isPlaying && !isBuffering && unsupported266Msg == null && playErrorMsg == null) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "已暂停",
                                tint = Color(0xCCFFFFFF),
                                modifier = Modifier
                                    .size(72.dp)
                                    .align(Alignment.Center)
                            )
                        }

                        if (isCurrent && unsupported266Msg != null) {
                            Surface(
                                color = Color(0xCC1F1F1F),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 32.dp)
                            ) {
                                Text(
                                    text = unsupported266Msg!!,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                                )
                            }
                        }

                        if (isCurrent && playErrorMsg != null) {
                            Surface(
                                color = Color(0xCC3B1818),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 32.dp)
                            ) {
                                Text(
                                    text = playErrorMsg!!,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                                )
                            }
                        }

                        // Bottom gradient + info + right action bar
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC000000))
                                    )
                                )
                                .padding(start = 16.dp, end = 12.dp, bottom = 32.dp, top = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = drama.title,
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val synopsis = detail?.desc?.takeIf { it.isNotBlank() } ?: drama.desc
                                    if (synopsis.isNotBlank()) {
                                        Text(
                                            text = synopsis,
                                            color = Color(0xCCFFFFFF),
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Hongguo-style bottom quick episode pill bar
                                    Surface(
                                        color = Color(0x661C1C22),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable { showEpisodeSheet = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "选集 · ${ep.name} / 共 ${episodes.size} 集",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isCurrent && activeCodecLabel.isNotEmpty()) {
                                                Text(
                                                    text = activeCodecLabel,
                                                    color = Color(0xFF8CE99A),
                                                    fontSize = 10.sp
                                                )
                                            }
                                            Text(
                                                text = "›",
                                                color = Color(0xCCFFFFFF),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    DouyinActionButton(
                                        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        label = if (isFavorite) "已收藏" else "收藏",
                                        tint = if (isFavorite) Color(0xFFFF3B5C) else Color.White,
                                        onClick = {
                                            val added = config.toggleFavorite(drama)
                                            isFavorite = added
                                            if (config.syncAuthToken.isNotEmpty()) {
                                                scope.launch {
                                                    if (added) api.addRemoteFavorite(drama)
                                                    else api.removeRemoteFavorite(drama.id)
                                                }
                                            }
                                        }
                                    )
                                    DouyinActionButton(
                                        icon = Icons.Default.FormatListNumbered,
                                        label = "选集",
                                        onClick = { showEpisodeSheet = true }
                                    )
                                    DouyinActionButton(
                                        icon = Icons.Default.Hd,
                                        label = qualityLabel(selectedQualityKey),
                                        onClick = { showQualitySheet = true }
                                    )
                                    // Countdown timer icon below quality selector
                                    DouyinActionButton(
                                        icon = Icons.Default.Timer,
                                        label = if (countdownSeconds != null) formatTimerSec(countdownSeconds) else "定时",
                                        tint = if (countdownSeconds != null) Color(0xFFFFD43B) else Color.White,
                                        onClick = {
                                            if (countdownSeconds != null) {
                                                sliderMinutes = ((countdownSeconds + 59) / 60).coerceIn(1, 30).toFloat()
                                            }
                                            showCountdownSheet = true
                                        }
                                    )
                                    // Playback speed button below countdown timer
                                    DouyinActionButton(
                                        icon = Icons.Default.Speed,
                                        label = if (playbackSpeed == 1.0f) "倍速" else formatSpeedLabel(playbackSpeed),
                                        tint = if (playbackSpeed != 1.0f) Color(0xFF8CE99A) else Color.White,
                                        onClick = { showSpeedSheet = true }
                                    )
                                    // Source switcher button
                                    DouyinActionButton(
                                        icon = Icons.Default.SwapHoriz,
                                        label = "换源",
                                        onClick = {
                                            scope.launch {
                                                api.fetchSources().onSuccess { (active, list) ->
                                                    activeSourceId = active
                                                    sourcesList = list
                                                }
                                            }
                                            showSourceSheet = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Horizontal-drag-only progress bar
                if (durationMs > 0L && unsupported266Msg == null) {
                    val liveFraction = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val displayFraction = if (isSeeking) seekFraction else liveFraction
                    var barWidthPx by remember { mutableFloatStateOf(1f) }

                    Box(
                        contentAlignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(28.dp)
                            .padding(horizontal = 10.dp)
                            .onSizeChanged { size ->
                                barWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            }
                            .pointerInput(durationMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isSeeking = true
                                        seekFraction = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        seekFraction = (seekFraction + dragAmount / barWidthPx).coerceIn(0f, 1f)
                                    },
                                    onDragEnd = {
                                        val targetMs = (seekFraction * durationMs).toLong()
                                        exoPlayer.seekTo(targetMs)
                                        currentPosMs = targetMs
                                        isSeeking = false
                                    },
                                    onDragCancel = {
                                        isSeeking = false
                                    }
                                )
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .height(if (isSeeking) 5.dp else 2.5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0x44FFFFFF))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(displayFraction)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSeeking,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 120.dp)
                ) {
                    val targetMs = (seekFraction * durationMs).toLong()
                    Surface(
                        color = Color(0xCC000000),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${formatMs(targetMs)} / ${formatMs(durationMs)}",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isLongPressSpeed,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Surface(
                color = Color(0xAA000000),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = "2.0x 倍速播放中",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showHeartAnim,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF3B5C),
                modifier = Modifier.size(96.dp)
            )
        }
    }

    // Center long-press Function Menu
    if (showFunctionMenu) {
        ModalBottomSheet(onDismissRequest = { showFunctionMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "播放功能菜单",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = Color(0xFF1F1F1F),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "返回桌面后停止播放视频",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "开启后切出 App 或锁屏立即暂停声音",
                                color = Color(0xFFAAAAAA),
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = stopOnBackground,
                            onCheckedChange = { checked ->
                                stopOnBackground = checked
                                config.stopOnBackground = checked
                            }
                        )
                    }
                }
                Surface(
                    color = Color(0xFF1F1F1F),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showFunctionMenu = false
                            showCountdownSheet = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "定时关闭 App（1-30分钟）",
                            color = Color.White,
                            fontSize = 15.sp
                        )
                        Text(
                            text = if (countdownSeconds != null) formatTimerSec(countdownSeconds) else "未开启",
                            color = if (countdownSeconds != null) Color(0xFFFFD43B) else Color(0xFFAAAAAA),
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Countdown Timer Sheet (1-30 minutes draggable timeline)
    if (showCountdownSheet) {
        ModalBottomSheet(onDismissRequest = { showCountdownSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "定时关闭 App",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                val targetMins = sliderMinutes.roundToInt().coerceIn(1, 30)
                Text(
                    text = if (countdownSeconds != null) {
                        "倒计时进行中：剩余 ${formatTimerSec(countdownSeconds)}（拖动下方时间线可重新设定）"
                    } else {
                        "拖动时间线开始倒计时：${targetMins} 分钟后自动关闭"
                    },
                    color = if (countdownSeconds != null) Color(0xFFFFD43B) else Color(0xFFCCCCCC),
                    fontSize = 14.sp
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = sliderMinutes,
                        onValueChange = { sliderMinutes = it },
                        onValueChangeFinished = {
                            onSetCountdownMinutes(sliderMinutes.roundToInt().coerceIn(1, 30))
                        },
                        valueRange = 1f..30f,
                        steps = 28,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFFFD43B),
                            activeTrackColor = Color(0xFFFFD43B),
                            inactiveTrackColor = Color(0xFF444444)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1 分钟", fontSize = 12.sp, color = Color(0xFFAAAAAA))
                        Text("${targetMins} 分钟", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD43B))
                        Text("30 分钟", fontSize = 12.sp, color = Color(0xFFAAAAAA))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (countdownSeconds != null) {
                        OutlinedButton(
                            onClick = {
                                onSetCountdownMinutes(0)
                                showCountdownSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("取消倒计时")
                        }
                    }
                    Button(
                        onClick = {
                            onSetCountdownMinutes(targetMins)
                            showCountdownSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD43B), contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("立即开始 (${targetMins}分钟)")
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showEpisodeSheet && episodes.isNotEmpty()) {
        var cacheMode by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { showEpisodeSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${drama.title}（共 ${episodes.size} 集）",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = if (cacheMode) "完成缓存" else "缓存剧集",
                            fontSize = 13.sp,
                            color = if (cacheMode) Color(0xFFFFD43B) else Color(0xFF74C0FC),
                            modifier = Modifier.clickable { cacheMode = !cacheMode }
                        )
                        Text(
                            text = "刷新",
                            fontSize = 13.sp,
                            color = Color(0xFF8CE99A),
                            modifier = Modifier.clickable {
                                showEpisodeSheet = false
                                detailRetryTrigger++
                            }
                        )
                    }
                }
                if (episodes.size <= 5 && episodes.any { it.id.startsWith("v1_") }) {
                    Surface(
                        color = Color(0xFF332612),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clickable {
                                showEpisodeSheet = false
                                detailRetryTrigger++
                            }
                    ) {
                        Text(
                            text = "当前仅获取到 ${episodes.size} 集试看（上游风控），点击此处重试完整剧集或使用右侧「换源」",
                            color = Color(0xFFFFD43B),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                if (cacheMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "点击单集下载/删除本地缓存",
                            fontSize = 12.sp,
                            color = Color(0xFFAAAAAA)
                        )
                        Surface(
                            color = Color(0xFF1E3A5F),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.clickable {
                                detail?.let { d -> offlineCache.cacheAllEpisodesAsync(drama, d) }
                            }
                        ) {
                            Text(
                                text = "缓存全集",
                                color = Color(0xFF74C0FC),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(320.dp)
                ) {
                    itemsIndexed(episodes) { idx, ep ->
                        val active = idx == pagerState.currentPage
                        val played = playedEpisodeIds[ep.id] == true
                        val isCached = offlineCache.cachedEpisodes.containsKey(ep.id)
                        val progress = offlineCache.downloadProgress[ep.id]
                        val bgColor = when {
                            active -> Color(0xFFFF3B5C)
                            played -> Color(0xFF2E7D32)
                            else -> Color(0xFF2B2B2B)
                        }
                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                if (cacheMode) {
                                    if (isCached) {
                                        offlineCache.deleteCachedEpisode(ep.id)
                                    } else {
                                        offlineCache.cacheEpisodeAsync(drama, idx, ep, detail)
                                    }
                                } else {
                                    showEpisodeSheet = false
                                    scope.launch { pagerState.scrollToPage(idx) }
                                }
                            }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = ep.name,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (progress != null) {
                                    Text(
                                        text = "${(progress * 100).toInt()}%",
                                        color = Color(0xFFFFD43B),
                                        fontSize = 10.sp
                                    )
                                } else if (isCached) {
                                    Text(
                                        text = "已缓存",
                                        color = Color(0xFF74C0FC),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(onDismissRequest = { showQualitySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "清晰度选择（仅支持 H.264 / H.265 硬解）",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                val options = currentOptions.ifEmpty {
                    listOf(
                        QualityOption("auto", "自动（最高）", 1080, "hevc", false, false, ""),
                        QualityOption("1080p", "1080P", 1080, "hevc", false, false, ""),
                        QualityOption("compat", "360P 兼容", 360, "h264", false, false, "")
                    )
                }
                options.forEach { opt ->
                    val is266 = isVvc(opt.codec)
                    val selected = opt.key == selectedQualityKey
                    Surface(
                        color = if (selected) Color(0xFF333333) else Color(0xFF1F1F1F),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedQualityKey = opt.key
                                config.preferredQuality = opt.key
                                showQualitySheet = false
                                reloadTrigger++
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${opt.label} (${opt.codec.uppercase().ifEmpty { "AUTO" }})",
                                color = if (is266) Color(0xFFFF8787) else Color.White,
                                fontSize = 15.sp
                            )
                            Text(
                                text = when {
                                    is266 -> "266 不支持"
                                    selected -> "当前"
                                    else -> "硬解"
                                },
                                color = if (is266) Color(0xFFFF8787) else Color(0xFF8CE99A),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showSpeedSheet) {
        val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "倍速播放",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                speedOptions.forEach { speed ->
                    val selected = playbackSpeed == speed
                    Surface(
                        color = if (selected) Color(0xFF333333) else Color(0xFF1F1F1F),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                playbackSpeed = speed
                                exoPlayer.setPlaybackSpeed(speed)
                                showSpeedSheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (speed == 1.0f) "1.0x（正常）" else formatSpeedLabel(speed),
                                color = Color.White,
                                fontSize = 15.sp
                            )
                            if (selected) {
                                Text(
                                    text = "当前",
                                    color = Color(0xFF8CE99A),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = Color(0xFF18181C),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "切换短剧片源",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (sourcesList.isEmpty()) {
                    Text(
                        text = "正在获取片源列表...",
                        color = Color(0xFF9E9EA8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    sourcesList.forEach { src ->
                        val selected = src.id == activeSourceId
                        Surface(
                            color = if (selected) Color(0xFF1D2B48) else Color(0xFF22222A),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSourceSheet = false
                                    if (!selected) {
                                        scope.launch {
                                            api.setActiveSource(src.id).onSuccess { newActive ->
                                                activeSourceId = newActive
                                                onSourceChanged()
                                            }
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = src.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (src.version.isNotEmpty()) {
                                        Text(
                                            text = "v${src.version}",
                                            color = Color(0xFF9E9EA8),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Text(
                                    text = if (selected) "当前使用" else "切换",
                                    color = if (selected) Color(0xFF5291FF) else Color(0xFF9E9EA8),
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DouyinActionButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = label,
            color = if (tint != Color.White && label.contains(":")) tint else Color.White,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

private fun isVvc(codec: String): Boolean {
    val c = codec.lowercase()
    return c == "vvc" || c == "h266" || c == "h.266"
}

private fun pickSupportedOption(options: List<QualityOption>, preferredKey: String): QualityOption? {
    if (options.isEmpty()) return null
    if (preferredKey != "auto") {
        val exact = options.firstOrNull { it.key == preferredKey }
        if (exact != null) {
            if (isVvc(exact.codec) || exact.transcode || exact.hls) return null
            return exact
        }
    }
    val supported = options.filter { !isVvc(it.codec) && !it.transcode && !it.hls }
    return supported.firstOrNull { it.key == "auto" }
        ?: supported.maxByOrNull { it.height }
}

private fun qualityLabel(key: String): String = when (key) {
    "auto" -> "自动"
    "compat" -> "360P"
    else -> key.uppercase()
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}

private fun formatTimerSec(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private fun formatSpeedLabel(speed: Float): String {
    return if (speed % 1f == 0f) {
        "${speed.toInt()}.0x"
    } else {
        "${speed}x"
    }
}
