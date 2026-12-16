package com.hongguo.player.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AppConfig(context: Context) {
    private val prefs = context.getSharedPreferences("hongguo_config", Context.MODE_PRIVATE)

    var serverHost: String
        get() = prefs.getString("server_host", DEFAULT_HOST) ?: DEFAULT_HOST
        set(value) = prefs.edit().putString("server_host", value.trim()).apply()

    var serverPort: String
        get() = prefs.getString("server_port", DEFAULT_PORT) ?: DEFAULT_PORT
        set(value) = prefs.edit().putString("server_port", value.trim()).apply()

    var token: String
        get() = prefs.getString("token", DEFAULT_TOKEN) ?: DEFAULT_TOKEN
        set(value) = prefs.edit().putString("token", value.trim()).apply()

    var preferredQuality: String
        get() = prefs.getString("preferred_quality", "auto") ?: "auto"
        set(value) = prefs.edit().putString("preferred_quality", value).apply()

    var stopOnBackground: Boolean
        get() = prefs.getBoolean("stop_on_background", true)
        set(value) = prefs.edit().putBoolean("stop_on_background", value).apply()

    // ---- Proxy & WireGuard Settings ----
    var proxyEnabled: Boolean
        get() = prefs.getBoolean("proxy_enabled", false)
        set(value) = prefs.edit().putBoolean("proxy_enabled", value).apply()

    /**
     * "smart_fnconnect": 智能分流（内网直连 / 外网 FN Connect 优先）
     * "smart": 智能分流（内网直连优先，无法直连时走 WireGuard）
     * "always_wg": 始终使用 WireGuard 代理
     * "direct": 仅直连
     */
    var proxyNetworkMode: String
        get() = prefs.getString("proxy_network_mode", "smart") ?: "smart"
        set(value) = prefs.edit().putString("proxy_network_mode", value).apply()

    var fnConnectUrl: String
        get() = prefs.getString("fn_connect_url", DEFAULT_FNCONNECT_URL) ?: DEFAULT_FNCONNECT_URL
        set(value) = prefs.edit().putString("fn_connect_url", value.trim().trimEnd('/')).apply()

    // ---- Server Account Sync (History & Favorites) ----
    var syncUsername: String
        get() = prefs.getString("sync_username", "") ?: ""
        set(value) = prefs.edit().putString("sync_username", value.trim()).apply()

    var syncAuthToken: String
        get() = prefs.getString("sync_auth_token", "") ?: ""
        set(value) = prefs.edit().putString("sync_auth_token", value.trim()).apply()

    var wgPrivateKey: String
        get() = prefs.getString("wg_private_key", "") ?: ""
        set(value) = prefs.edit().putString("wg_private_key", value.trim()).apply()

    var wgAddress: String
        get() = prefs.getString("wg_address", "10.8.0.2/24") ?: "10.8.0.2/24"
        set(value) = prefs.edit().putString("wg_address", value.trim()).apply()

    var wgDns: String
        get() = prefs.getString("wg_dns", "223.5.5.5") ?: "223.5.5.5"
        set(value) = prefs.edit().putString("wg_dns", value.trim()).apply()

    var wgPeerPublicKey: String
        get() = prefs.getString("wg_peer_public_key", "") ?: ""
        set(value) = prefs.edit().putString("wg_peer_public_key", value.trim()).apply()

    var wgPresharedKey: String
        get() = prefs.getString("wg_preshared_key", "") ?: ""
        set(value) = prefs.edit().putString("wg_preshared_key", value.trim()).apply()

    var wgEndpoint: String
        get() = prefs.getString("wg_endpoint", "") ?: ""
        set(value) = prefs.edit().putString("wg_endpoint", value.trim()).apply()

    var wgAllowedIps: String
        get() = prefs.getString("wg_allowed_ips", "192.168.1.0/24") ?: "192.168.1.0/24"
        set(value) = prefs.edit().putString("wg_allowed_ips", value.trim()).apply()

    var wgPersistentKeepalive: String
        get() = prefs.getString("wg_persistent_keepalive", "25") ?: "25"
        set(value) = prefs.edit().putString("wg_persistent_keepalive", value.trim()).apply()

    fun isWgConfigured(): Boolean =
        wgPrivateKey.isNotBlank() &&
            wgAddress.isNotBlank() &&
            wgPeerPublicKey.isNotBlank() &&
            wgEndpoint.isNotBlank()

    fun buildWgConfigText(): String = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = $wgPrivateKey")
        appendLine("Address = $wgAddress")
        if (wgDns.isNotBlank()) {
            appendLine("DNS = $wgDns")
        }
        appendLine()
        appendLine("[Peer]")
        appendLine("PublicKey = $wgPeerPublicKey")
        if (wgPresharedKey.isNotBlank()) {
            appendLine("PresharedKey = $wgPresharedKey")
        }
        appendLine("Endpoint = $wgEndpoint")
        appendLine("AllowedIPs = ${wgAllowedIps.ifBlank { "192.168.1.0/24" }}")
        val ka = wgPersistentKeepalive.toIntOrNull()
        if (ka != null && ka > 0) {
            appendLine("PersistentKeepalive = $ka")
        }
    }

    fun importWgConfText(raw: String): Boolean {
        var section = ""
        var priv = ""
        var addr = ""
        var dns = ""
        var pub = ""
        var psk = ""
        var ep = ""
        var allowed = ""
        var ka = ""
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEach
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                section = trimmed.lowercase()
                return@forEach
            }
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val k = trimmed.substring(0, eqIdx).trim().lowercase()
            val v = trimmed.substring(eqIdx + 1).trim()
            when {
                section == "[interface]" && k == "privatekey" -> priv = v
                section == "[interface]" && k == "address" -> addr = v
                section == "[interface]" && k == "dns" -> dns = v
                section == "[peer]" && k == "publickey" -> pub = v
                section == "[peer]" && k == "presharedkey" -> psk = v
                section == "[peer]" && k == "endpoint" -> ep = v
                section == "[peer]" && k == "allowedips" -> allowed = v
                section == "[peer]" && k == "persistentkeepalive" -> ka = v
            }
        }
        if (priv.isBlank() || pub.isBlank() || ep.isBlank()) return false
        wgPrivateKey = priv
        if (addr.isNotBlank()) wgAddress = addr
        wgDns = dns
        wgPeerPublicKey = pub
        wgPresharedKey = psk
        wgEndpoint = ep
        if (allowed.isNotBlank()) wgAllowedIps = allowed
        if (ka.isNotBlank()) wgPersistentKeepalive = ka
        return true
    }

    fun buildBaseUrl(host: String = serverHost, port: String = serverPort): String {
        val rawHost = host.trim().trimEnd('/')
        if (rawHost.isEmpty()) return ""
        val withScheme = if (rawHost.startsWith("http://") || rawHost.startsWith("https://")) {
            rawHost
        } else {
            "http://$rawHost"
        }
        val cleanPort = port.trim()
        if (cleanPort.isEmpty()) return withScheme
        val hostPart = withScheme.substringAfter("://")
        return if (hostPart.contains(":")) {
            withScheme
        } else {
            "$withScheme:$cleanPort"
        }
    }

    // ---- Search History ----
    fun getSearchHistory(): List<String> {
        val raw = prefs.getString("search_history_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val list = getSearchHistory().toMutableList()
        list.removeAll { it == clean }
        list.add(0, clean)
        val trimmed = list.take(15)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs.edit().putString("search_history_json", arr.toString()).apply()
    }

    fun clearSearchHistory() {
        prefs.edit().putString("search_history_json", "[]").apply()
    }

    // ---- Favorites (with metadata) ----
    fun getFavorites(): List<DramaItem> {
        val raw = prefs.getString("favorites_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                DramaItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    cover = o.optString("cover"),
                    remarks = o.optString("remarks"),
                )
            }.filter { it.id.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isFavorite(dramaId: String): Boolean {
        if (getFavorites().any { it.id == dramaId }) return true
        // Backward compatibility with v1 StringSet
        val legacy = prefs.getStringSet("favorites", emptySet()) ?: emptySet()
        return legacy.contains(dramaId)
    }

    fun toggleFavorite(drama: DramaItem): Boolean {
        val list = getFavorites().toMutableList()
        val existed = list.any { it.id == drama.id }
        val added: Boolean
        if (existed) {
            list.removeAll { it.id == drama.id }
            added = false
        } else {
            list.add(0, drama)
            added = true
        }
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("title", d.title)
                    put("cover", d.cover)
                    put("remarks", d.remarks)
                }
            )
        }
        prefs.edit().putString("favorites_json", arr.toString()).apply()
        return added
    }

    // ---- Watch History & Last Playback Progress ----
    fun getWatchHistory(): List<WatchHistoryItem> {
        val raw = prefs.getString("watch_history_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                WatchHistoryItem(
                    dramaId = o.optString("dramaId"),
                    title = o.optString("title"),
                    cover = o.optString("cover"),
                    remarks = o.optString("remarks"),
                    episodeIndex = o.optInt("episodeIndex", 0),
                    episodeId = o.optString("episodeId"),
                    episodeName = o.optString("episodeName"),
                    positionMs = o.optLong("positionMs", 0L),
                    durationMs = o.optLong("durationMs", 0L),
                    updatedAt = o.optLong("updatedAt", 0L),
                )
            }.filter { it.dramaId.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getLastPlayed(): WatchHistoryItem? = getWatchHistory().firstOrNull()

    fun getDramaProgress(dramaId: String): WatchHistoryItem? =
        getWatchHistory().firstOrNull { it.dramaId == dramaId }

    fun saveWatchProgress(item: WatchHistoryItem) {
        val list = getWatchHistory().toMutableList()
        list.removeAll { it.dramaId == item.dramaId }
        list.add(0, item)
        val trimmed = list.take(50)
        val arr = JSONArray()
        trimmed.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("dramaId", h.dramaId)
                    put("title", h.title)
                    put("cover", h.cover)
                    put("remarks", h.remarks)
                    put("episodeIndex", h.episodeIndex)
                    put("episodeId", h.episodeId)
                    put("episodeName", h.episodeName)
                    put("positionMs", h.positionMs)
                    put("durationMs", h.durationMs)
                    put("updatedAt", h.updatedAt)
                }
            )
        }
        prefs.edit().putString("watch_history_json", arr.toString()).apply()
    }

    fun clearWatchHistory() {
        prefs.edit().putString("watch_history_json", "[]").apply()
    }

    // ---- Played Episodes per Drama ----
    fun getPlayedEpisodeIds(dramaId: String): Set<String> {
        if (dramaId.isBlank()) return emptySet()
        val raw = prefs.getString("played_eps_$dramaId", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optString(idx).takeIf { it.isNotBlank() }
            }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun markEpisodePlayed(dramaId: String, episodeId: String) {
        if (dramaId.isBlank() || episodeId.isBlank()) return
        val current = getPlayedEpisodeIds(dramaId)
        if (current.contains(episodeId)) return
        val arr = JSONArray()
        current.forEach { arr.put(it) }
        arr.put(episodeId)
        prefs.edit().putString("played_eps_$dramaId", arr.toString()).apply()
    }

    // ---- Remote Sync Merge Helpers ----
    fun mergeRemoteHistory(remote: List<WatchHistoryItem>) {
        val map = linkedMapOf<String, WatchHistoryItem>()
        getWatchHistory().forEach { map[it.dramaId] = it }
        remote.forEach { r ->
            val local = map[r.dramaId]
            if (local == null || r.updatedAt >= local.updatedAt) {
                map[r.dramaId] = r.copy(
                    episodeId = local?.episodeId?.takeIf { it.isNotBlank() } ?: r.episodeId,
                    remarks = local?.remarks?.takeIf { it.isNotBlank() } ?: r.remarks,
                )
            }
        }
        val sorted = map.values.sortedByDescending { it.updatedAt }.take(50)
        val arr = JSONArray()
        sorted.forEach { h ->
            arr.put(
                JSONObject().apply {
                    put("dramaId", h.dramaId)
                    put("title", h.title)
                    put("cover", h.cover)
                    put("remarks", h.remarks)
                    put("episodeIndex", h.episodeIndex)
                    put("episodeId", h.episodeId)
                    put("episodeName", h.episodeName)
                    put("positionMs", h.positionMs)
                    put("durationMs", h.durationMs)
                    put("updatedAt", h.updatedAt)
                }
            )
        }
        prefs.edit().putString("watch_history_json", arr.toString()).apply()
    }

    fun mergeRemoteFavorites(remote: List<DramaItem>) {
        val map = linkedMapOf<String, DramaItem>()
        remote.forEach { map[it.id] = it }
        getFavorites().forEach { if (!map.containsKey(it.id)) map[it.id] = it }
        val arr = JSONArray()
        map.values.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("title", d.title)
                    put("cover", d.cover)
                    put("remarks", d.remarks)
                }
            )
        }
        prefs.edit().putString("favorites_json", arr.toString()).apply()
    }

    // ---- Cached Drama Detail for Offline Playback ----
    fun saveCachedDramaDetail(detail: DramaDetail) {
        if (detail.id.isBlank() || detail.episodes.isEmpty()) return
        val obj = JSONObject().apply {
            put("id", detail.id)
            put("title", detail.title)
            put("cover", detail.cover)
            put("desc", detail.desc)
            put("remarks", detail.remarks)
            put("tags", JSONArray(detail.tags))
            val epArr = JSONArray()
            detail.episodes.forEach { ep ->
                epArr.put(JSONObject().apply {
                    put("id", ep.id)
                    put("name", ep.name)
                })
            }
            put("episodes", epArr)
        }
        prefs.edit().putString("cached_detail_${detail.id}", obj.toString()).apply()
    }

    fun getCachedDramaDetail(dramaId: String): DramaDetail? {
        val raw = prefs.getString("cached_detail_$dramaId", null) ?: return null
        return try {
            val o = JSONObject(raw)
            val tagsArr = o.optJSONArray("tags")
            val tags = if (tagsArr != null) (0 until tagsArr.length()).map { tagsArr.optString(it) } else emptyList()
            val epArr = o.optJSONArray("episodes") ?: JSONArray()
            val eps = (0 until epArr.length()).map { idx ->
                val e = epArr.getJSONObject(idx)
                EpisodeItem(id = e.optString("id"), name = e.optString("name"))
            }
            if (eps.isEmpty()) return null
            DramaDetail(
                id = o.optString("id", dramaId),
                title = o.optString("title"),
                cover = o.optString("cover"),
                desc = o.optString("desc"),
                remarks = o.optString("remarks"),
                tags = tags,
                episodes = eps,
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_HOST = ""
        const val DEFAULT_PORT = "8787"
        const val DEFAULT_TOKEN = ""
        const val DEFAULT_FNCONNECT_URL = ""
    }
}
