package com.hongguo.player.network

import com.hongguo.player.data.AppConfig
import com.hongguo.player.data.CategoryItem
import com.hongguo.player.data.DramaDetail
import com.hongguo.player.data.DramaItem
import com.hongguo.player.data.EpisodeItem
import com.hongguo.player.data.HomeResponse
import com.hongguo.player.data.PlayInfo
import com.hongguo.player.data.QualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HongguoApi(private val config: AppConfig) {
    @Volatile
    var activeOverrideBaseUrl: String? = null

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun resolveBaseUrl(): String =
        activeOverrideBaseUrl?.takeIf { it.isNotBlank() }?.trimEnd('/') ?: config.buildBaseUrl()

    private fun getJson(
        path: String,
        baseUrl: String = resolveBaseUrl(),
        token: String = config.token,
    ): JSONObject = requestJson("GET", path, null, baseUrl, token, useUserAuth = false)

    private fun requestJson(
        method: String,
        path: String,
        bodyJson: JSONObject? = null,
        baseUrl: String = resolveBaseUrl(),
        token: String = config.token,
        useUserAuth: Boolean = true,
    ): JSONObject {
        val url = "$baseUrl$path"
        val reqBuilder = Request.Builder().url(url)
        if (token.isNotEmpty()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        if (useUserAuth && config.syncAuthToken.isNotEmpty()) {
            reqBuilder.header("x-auth-token", config.syncAuthToken)
        }
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val reqBody = bodyJson?.toString()?.toRequestBody(mediaType)
        when (method.uppercase()) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post(reqBody ?: "{}".toRequestBody(mediaType))
            "PUT" -> reqBuilder.put(reqBody ?: "{}".toRequestBody(mediaType))
            "DELETE" -> if (reqBody != null) reqBuilder.delete(reqBody) else reqBuilder.delete()
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                val msg = try {
                    val errObj = JSONObject(bodyStr)
                    errObj.optString("error")
                        .ifEmpty { errObj.optString("message") }
                        .ifEmpty { "HTTP ${resp.code}" }
                } catch (_: Exception) {
                    "HTTP ${resp.code}"
                }
                throw IllegalStateException(msg)
            }
            return if (bodyStr.isBlank()) JSONObject() else JSONObject(bodyStr)
        }
    }

    suspend fun testConnection(host: String, port: String, token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = config.buildBaseUrl(host, port)
            val health = getJson("/health", baseUrl, token)
            val ok = health.optBoolean("ok", false)
            if (!ok) error("服务状态异常")
            // Also verify token against /api/home
            getJson("/api/home?page=1", baseUrl, token)
            val version = health.optString("version", "")
            "连接成功（服务端版本 $version）"
        }
    }

    suspend fun fetchHome(page: Int = 1): Result<HomeResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val obj = getJson("/api/home?page=$page")
            parseHomeResponse(obj)
        }
    }

    suspend fun fetchCategory(tid: String, page: Int = 1): Result<HomeResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedTid = URLEncoder.encode(tid, "UTF-8")
            val obj = getJson("/api/category?tid=$encodedTid&page=$page")
            parseHomeResponse(obj)
        }
    }

    suspend fun search(keyword: String, page: Int = 1): Result<List<DramaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(keyword, "UTF-8")
            val obj = getJson("/api/search?q=$encoded&page=$page")
            parseDramaList(obj.optJSONArray("items"))
        }
    }

    suspend fun fetchDetail(dramaId: String): Result<DramaDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(dramaId, "UTF-8")
            val obj = getJson("/api/detail?id=$encoded")
            val episodes = mutableListOf<EpisodeItem>()
            val epArr = obj.optJSONArray("episodes")
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val ep = epArr.getJSONObject(i)
                    episodes.add(
                        EpisodeItem(
                            id = ep.optString("id"),
                            name = ep.optString("name", "第 ${i + 1} 集"),
                        )
                    )
                }
            }
            DramaDetail(
                id = obj.optString("id", dramaId),
                title = obj.optString("title"),
                cover = obj.optString("cover"),
                desc = obj.optString("desc"),
                remarks = obj.optString("remarks"),
                tags = parseStringList(obj.optJSONArray("tags")),
                episodes = episodes,
            )
        }
    }

    suspend fun fetchPlayInfo(episodeId: String): Result<PlayInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = URLEncoder.encode(episodeId, "UTF-8")
            val obj = getJson("/api/play?id=$encoded")
            val qualityObj = obj.optJSONObject("quality")
            val optArr = qualityObj?.optJSONArray("options")
            val options = mutableListOf<QualityOption>()
            if (optArr != null) {
                for (i in 0 until optArr.length()) {
                    val item = optArr.getJSONObject(i)
                    options.add(
                        QualityOption(
                            key = item.optString("key"),
                            label = item.optString("label"),
                            height = item.optInt("height"),
                            codec = item.optString("codec").lowercase(),
                            transcode = item.optBoolean("transcode", false),
                            hls = item.optBoolean("hls", false),
                            url = item.optString("url"),
                        )
                    )
                }
            }
            PlayInfo(
                type = obj.optString("type"),
                url = obj.optString("url"),
                contentType = obj.optString("contentType"),
                options = options,
            )
        }
    }

    fun resolveStreamUrl(relativeOrAbsoluteUrl: String): String {
        val baseUrl = resolveBaseUrl()
        val full = if (relativeOrAbsoluteUrl.startsWith("http://") || relativeOrAbsoluteUrl.startsWith("https://")) {
            relativeOrAbsoluteUrl
        } else {
            "$baseUrl$relativeOrAbsoluteUrl"
        }
        val token = config.token
        return if (token.isNotEmpty() && !full.contains("at=")) {
            val sep = if (full.contains("?")) "&" else "?"
            "$full${sep}at=${URLEncoder.encode(token, "UTF-8")}"
        } else {
            full
        }
    }

    // ---- Sources (直播源 / 片源切换) ----
    suspend fun fetchSources(): Result<Pair<String, List<com.hongguo.player.data.SourceItem>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val obj = getJson("/api/sources")
                val active = obj.optString("active")
                val arr = obj.optJSONArray("sources") ?: JSONArray()
                val list = (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val id = o.optString("id")
                    if (id.isBlank() || id == "template") return@mapNotNull null
                    com.hongguo.player.data.SourceItem(
                        id = id,
                        name = o.optString("name", id),
                        version = o.optString("version"),
                        active = o.optBoolean("active", id == active),
                    )
                }
                active to list
            }
        }

    suspend fun setActiveSource(sourceId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply { put("id", sourceId) }
            val res = requestJson("POST", "/api/sources/active", body, useUserAuth = false)
            res.optString("active", sourceId)
        }
    }

    // ---- Account Auth & Cross-Device Sync ----
    suspend fun authRegister(username: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("username", username.trim())
                put("password", password)
            }
            val res = requestJson("POST", "/api/auth/register", body, useUserAuth = false)
            val tok = res.optString("token")
            val userObj = res.optJSONObject("user")
            val uname = userObj?.optString("username")?.ifEmpty { username.trim() } ?: username.trim()
            if (tok.isBlank()) error("注册返回令牌为空")
            config.syncAuthToken = tok
            config.syncUsername = uname
            uname
        }
    }

    suspend fun authLogin(username: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("username", username.trim())
                put("password", password)
            }
            val res = requestJson("POST", "/api/auth/login", body, useUserAuth = false)
            val tok = res.optString("token")
            val userObj = res.optJSONObject("user")
            val uname = userObj?.optString("username")?.ifEmpty { username.trim() } ?: username.trim()
            if (tok.isBlank()) error("登录返回令牌为空")
            config.syncAuthToken = tok
            config.syncUsername = uname
            uname
        }
    }

    suspend fun authLogout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.syncAuthToken.isNotEmpty()) {
                runCatching { requestJson("POST", "/api/auth/logout", JSONObject(), useUserAuth = true) }
            }
            config.syncAuthToken = ""
            config.syncUsername = ""
        }
    }

    suspend fun fetchRemoteHistory(limit: Int = 100): Result<List<com.hongguo.player.data.WatchHistoryItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val obj = requestJson("GET", "/api/me/history?limit=$limit", useUserAuth = true)
                val arr = obj.optJSONArray("items") ?: JSONArray()
                (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val id = o.optString("id")
                    if (id.isBlank()) return@mapNotNull null
                    com.hongguo.player.data.WatchHistoryItem(
                        dramaId = id,
                        title = o.optString("title"),
                        cover = o.optString("cover"),
                        remarks = "",
                        episodeIndex = o.optInt("epIdx", 0),
                        episodeId = "",
                        episodeName = o.optString("epName"),
                        positionMs = (o.optDouble("pos", 0.0) * 1000.0).toLong().coerceAtLeast(0L),
                        durationMs = (o.optDouble("dur", 0.0) * 1000.0).toLong().coerceAtLeast(0L),
                        updatedAt = o.optLong("at", 0L),
                    )
                }
            }
        }

    suspend fun pushRemoteHistory(item: com.hongguo.player.data.WatchHistoryItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (config.syncAuthToken.isBlank()) return@runCatching
                val body = JSONObject().apply {
                    put("source", "hongguo")
                    put("id", item.dramaId)
                    put("title", item.title)
                    put("cover", item.cover)
                    put("lineIdx", 0)
                    put("lineName", "")
                    put("epIdx", item.episodeIndex)
                    put("epName", item.episodeName)
                    put("pos", item.positionMs / 1000.0)
                    put("dur", item.durationMs / 1000.0)
                    put("at", item.updatedAt)
                }
                requestJson("PUT", "/api/me/history", body, useUserAuth = true)
                Unit
            }
        }

    suspend fun clearRemoteHistory(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.syncAuthToken.isBlank()) return@runCatching
            requestJson("DELETE", "/api/me/history", useUserAuth = true)
            Unit
        }
    }

    suspend fun fetchRemoteFavorites(): Result<List<DramaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val obj = requestJson("GET", "/api/me/favorites", useUserAuth = true)
            val arr = obj.optJSONArray("items") ?: JSONArray()
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isBlank()) return@mapNotNull null
                DramaItem(
                    id = id,
                    title = o.optString("title"),
                    cover = o.optString("cover"),
                    remarks = o.optString("remarks"),
                )
            }
        }
    }

    suspend fun addRemoteFavorite(drama: DramaItem): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.syncAuthToken.isBlank()) return@runCatching
            val body = JSONObject().apply {
                put("source", "hongguo")
                put("id", drama.id)
                put("title", drama.title)
                put("cover", drama.cover)
                put("remarks", drama.remarks)
            }
            requestJson("POST", "/api/me/favorites", body, useUserAuth = true)
            Unit
        }
    }

    suspend fun removeRemoteFavorite(dramaId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.syncAuthToken.isBlank()) return@runCatching
            val encId = URLEncoder.encode(dramaId, "UTF-8")
            requestJson("DELETE", "/api/me/favorites/hongguo/$encId", useUserAuth = true)
            Unit
        }
    }

    suspend fun syncAllWithServer(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (config.syncAuthToken.isBlank()) error("未登录同步账号")
            val remoteHist = fetchRemoteHistory().getOrThrow()
            val remoteFavs = fetchRemoteFavorites().getOrThrow()
            val localHistBefore = config.getWatchHistory()
            val localFavsBefore = config.getFavorites()

            config.mergeRemoteHistory(remoteHist)
            config.mergeRemoteFavorites(remoteFavs)

            // Push local items that are newer or missing on server
            val remoteHistMap = remoteHist.associateBy { it.dramaId }
            localHistBefore.forEach { local ->
                val rem = remoteHistMap[local.dramaId]
                if (rem == null || local.updatedAt > rem.updatedAt) {
                    runCatching { pushRemoteHistory(local) }
                }
            }
            val remoteFavIds = remoteFavs.map { it.id }.toSet()
            localFavsBefore.forEach { local ->
                if (!remoteFavIds.contains(local.id)) {
                    runCatching { addRemoteFavorite(local) }
                }
            }
            "已同步（历史 ${config.getWatchHistory().size} 条 · 收藏 ${config.getFavorites().size} 部）"
        }
    }

    suspend fun reportBug(
        category: String,
        message: String,
        stackTrace: String = "",
        appVersion: String = "5.0.0",
        deviceModel: String = "",
        androidVersion: String = "",
        extra: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("category", category)
                put("message", message)
                put("stackTrace", stackTrace)
                put("appVersion", appVersion)
                put("deviceModel", deviceModel)
                put("androidVersion", androidVersion)
                put("extra", extra)
            }
            val resp = requestJson("POST", "/api/bugs", body, useUserAuth = false)
            resp.optString("id", "ok")
        }
    }

    private fun parseHomeResponse(obj: JSONObject): HomeResponse {
        val classes = mutableListOf<CategoryItem>()
        val classArr = obj.optJSONArray("classes")
        if (classArr != null) {
            for (i in 0 until classArr.length()) {
                val c = classArr.getJSONObject(i)
                classes.add(CategoryItem(id = c.optString("id"), name = c.optString("name")))
            }
        }
        return HomeResponse(
            classes = classes,
            items = parseDramaList(obj.optJSONArray("items")),
        )
    }

    private fun parseDramaList(arr: JSONArray?): List<DramaItem> {
        val list = mutableListOf<DramaItem>()
        if (arr == null) return list
        for (i in 0 until arr.length()) {
            val d = arr.getJSONObject(i)
            list.add(
                DramaItem(
                    id = d.optString("id"),
                    title = d.optString("title"),
                    cover = d.optString("cover"),
                    remarks = d.optString("remarks"),
                    desc = d.optString("desc"),
                    tags = parseStringList(d.optJSONArray("tags")),
                )
            )
        }
        return list
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        val list = mutableListOf<String>()
        if (arr == null) return list
        for (i in 0 until arr.length()) {
            list.add(arr.optString(i))
        }
        return list
    }
}
