package com.hongguo.player.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.hongguo.player.network.HongguoApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class OfflineCacheManager(
    context: Context,
    private val config: AppConfig,
    private val api: HongguoApi,
) {
    private val cacheDir = File(context.applicationContext.filesDir, "episode_cache").apply {
        if (!exists()) mkdirs()
    }
    private val indexFile = File(cacheDir, "cache_index.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val cachedEpisodes = mutableStateMapOf<String, CachedEpisodeInfo>()
    val downloadProgress = mutableStateMapOf<String, Float>()

    init {
        loadIndex()
    }

    @Synchronized
    private fun loadIndex() {
        if (!indexFile.exists()) return
        runCatching {
            val arr = JSONArray(indexFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val epId = o.optString("episodeId")
                val path = o.optString("filePath")
                val file = File(path)
                if (epId.isNotBlank() && file.exists() && file.length() > 0L) {
                    cachedEpisodes[epId] = CachedEpisodeInfo(
                        dramaId = o.optString("dramaId"),
                        dramaTitle = o.optString("dramaTitle"),
                        dramaCover = o.optString("dramaCover"),
                        episodeId = epId,
                        episodeName = o.optString("episodeName"),
                        episodeIndex = o.optInt("episodeIndex", 0),
                        filePath = path,
                        fileSizeBytes = file.length(),
                        cachedAt = o.optLong("cachedAt", 0L),
                    )
                }
            }
        }
    }

    @Synchronized
    private fun saveIndex() {
        runCatching {
            val arr = JSONArray()
            cachedEpisodes.values.forEach { info ->
                arr.put(
                    JSONObject().apply {
                        put("dramaId", info.dramaId)
                        put("dramaTitle", info.dramaTitle)
                        put("dramaCover", info.dramaCover)
                        put("episodeId", info.episodeId)
                        put("episodeName", info.episodeName)
                        put("episodeIndex", info.episodeIndex)
                        put("filePath", info.filePath)
                        put("fileSizeBytes", info.fileSizeBytes)
                        put("cachedAt", info.cachedAt)
                    }
                )
            }
            indexFile.writeText(arr.toString())
        }
    }

    fun isCached(episodeId: String): Boolean = getCachedFile(episodeId) != null

    fun getCachedFile(episodeId: String): File? {
        val info = cachedEpisodes[episodeId] ?: return null
        val f = File(info.filePath)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun getCachedDramas(): List<Pair<DramaItem, List<CachedEpisodeInfo>>> {
        return cachedEpisodes.values
            .groupBy { it.dramaId }
            .mapNotNull { (dramaId, eps) ->
                val first = eps.firstOrNull() ?: return@mapNotNull null
                val drama = DramaItem(
                    id = dramaId,
                    title = first.dramaTitle,
                    cover = first.dramaCover,
                    remarks = "已缓存 ${eps.size} 集",
                )
                drama to eps.sortedBy { it.episodeIndex }
            }
    }

    fun totalCacheSizeBytes(): Long = cachedEpisodes.values.sumOf { it.fileSizeBytes }

    fun cacheEpisodeAsync(
        drama: DramaItem,
        episodeIndex: Int,
        episode: EpisodeItem,
        detail: DramaDetail? = null,
    ) {
        if (isCached(episode.id) || downloadProgress.containsKey(episode.id)) return
        scope.launch {
            cacheEpisode(drama, episodeIndex, episode, detail)
        }
    }

    fun cacheAllEpisodesAsync(drama: DramaItem, detail: DramaDetail) {
        scope.launch {
            config.saveCachedDramaDetail(detail)
            detail.episodes.forEachIndexed { idx, ep ->
                if (!isCached(ep.id) && !downloadProgress.containsKey(ep.id)) {
                    cacheEpisode(drama, idx, ep, detail)
                }
            }
        }
    }

    suspend fun cacheEpisode(
        drama: DramaItem,
        episodeIndex: Int,
        episode: EpisodeItem,
        detail: DramaDetail? = null,
    ): Result<CachedEpisodeInfo> = withContext(Dispatchers.IO) {
        runCatching {
            if (detail != null) {
                config.saveCachedDramaDetail(detail)
            }
            downloadProgress[episode.id] = 0.01f
            try {
                val playInfo = api.fetchPlayInfo(episode.id).getOrThrow()
                val supported = playInfo.options.filter { opt ->
                    val c = opt.codec.lowercase()
                    c != "vvc" && c != "h266" && c != "h.266" && !opt.transcode && !opt.hls
                }
                val chosen = supported.firstOrNull { it.key == config.preferredQuality }
                    ?: supported.firstOrNull { it.key == "auto" }
                    ?: supported.maxByOrNull { it.height }
                    ?: error("暂无可缓存的 MP4 视频流")

                val streamUrl = api.resolveStreamUrl(chosen.url)
                val reqBuilder = Request.Builder().url(streamUrl)
                if (config.token.isNotEmpty()) {
                    reqBuilder.header("Authorization", "Bearer ${config.token}")
                }

                val safeName = episode.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val tmpFile = File(cacheDir, "$safeName.tmp")
                val outFile = File(cacheDir, "$safeName.mp4")

                api.client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
                    val body = resp.body ?: error("空响应体")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var copied = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                copied += read
                                if (total > 0) {
                                    downloadProgress[episode.id] = (copied.toFloat() / total.toFloat()).coerceIn(0.01f, 0.99f)
                                }
                            }
                        }
                    }
                }
                if (outFile.exists()) outFile.delete()
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
                val info = CachedEpisodeInfo(
                    dramaId = drama.id,
                    dramaTitle = drama.title,
                    dramaCover = drama.cover,
                    episodeId = episode.id,
                    episodeName = episode.name,
                    episodeIndex = episodeIndex,
                    filePath = outFile.absolutePath,
                    fileSizeBytes = outFile.length(),
                    cachedAt = System.currentTimeMillis(),
                )
                cachedEpisodes[episode.id] = info
                saveIndex()
                info
            } finally {
                downloadProgress.remove(episode.id)
            }
        }
    }

    fun deleteCachedEpisode(episodeId: String) {
        val info = cachedEpisodes.remove(episodeId)
        if (info != null) {
            runCatching { File(info.filePath).delete() }
            saveIndex()
        }
    }

    fun deleteCachedDrama(dramaId: String) {
        val toRemove = cachedEpisodes.values.filter { it.dramaId == dramaId }.map { it.episodeId }
        toRemove.forEach { epId ->
            cachedEpisodes.remove(epId)?.let { runCatching { File(it.filePath).delete() } }
        }
        if (toRemove.isNotEmpty()) saveIndex()
    }

    fun clearAll() {
        cachedEpisodes.values.forEach { runCatching { File(it.filePath).delete() } }
        cachedEpisodes.clear()
        saveIndex()
    }
}
