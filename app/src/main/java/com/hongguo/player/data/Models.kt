package com.hongguo.player.data

data class CategoryItem(
    val id: String,
    val name: String,
)

data class DramaItem(
    val id: String,
    val title: String,
    val cover: String,
    val remarks: String,
    val desc: String = "",
    val tags: List<String> = emptyList(),
)

data class EpisodeItem(
    val id: String,
    val name: String,
)

data class DramaDetail(
    val id: String,
    val title: String,
    val cover: String,
    val desc: String,
    val remarks: String,
    val tags: List<String>,
    val episodes: List<EpisodeItem>,
)

data class QualityOption(
    val key: String,
    val label: String,
    val height: Int,
    val codec: String,
    val transcode: Boolean,
    val hls: Boolean,
    val url: String,
)

data class PlayInfo(
    val type: String,
    val url: String,
    val contentType: String,
    val options: List<QualityOption>,
)

data class HomeResponse(
    val classes: List<CategoryItem>,
    val items: List<DramaItem>,
)

data class WatchHistoryItem(
    val dramaId: String,
    val title: String,
    val cover: String,
    val remarks: String,
    val episodeIndex: Int,
    val episodeId: String,
    val episodeName: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    fun toDramaItem(): DramaItem = DramaItem(
        id = dramaId,
        title = title,
        cover = cover,
        remarks = remarks,
    )
}

data class CachedEpisodeInfo(
    val dramaId: String,
    val dramaTitle: String,
    val dramaCover: String,
    val episodeId: String,
    val episodeName: String,
    val episodeIndex: Int,
    val filePath: String,
    val fileSizeBytes: Long,
    val cachedAt: Long,
)

data class SourceItem(
    val id: String,
    val name: String,
    val version: String = "",
    val active: Boolean = false,
)
