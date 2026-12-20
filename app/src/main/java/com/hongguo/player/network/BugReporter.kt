package com.hongguo.player.network

import android.content.Context
import android.os.Build
import com.hongguo.player.data.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.ConcurrentHashMap

class BugReporter(
    private val context: Context,
    private val config: AppConfig,
    private val api: HongguoApi,
) {
    private val prefs = context.getSharedPreferences("dopamine_bugs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentLogs = ArrayDeque<String>()
    private val throttleMap = ConcurrentHashMap<String, Long>()
    private var crashHandlerInstalled = false

    val appVersionName: String
        get() = try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            pi.versionName ?: "5.0.0"
        } catch (_: Exception) {
            "5.0.0"
        }

    private val deviceModel: String
        get() = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private val androidVersion: String
        get() = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    fun recordLog(line: String) {
        synchronized(recentLogs) {
            if (recentLogs.size >= 40) recentLogs.removeFirst()
            recentLogs.addLast("${System.currentTimeMillis()}: $line")
        }
    }

    fun getRecentLogsText(): String = synchronized(recentLogs) {
        recentLogs.joinToString("\n")
    }

    fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                if (config.autoBugReportEnabled) {
                    val sw = StringWriter()
                    throwable.printStackTrace(PrintWriter(sw))
                    enqueuePending(
                        category = "crash",
                        message = "Crash on ${thread.name}: ${throwable.javaClass.simpleName}: ${throwable.message ?: ""}",
                        stackTrace = sw.toString().take(7000),
                        extra = getRecentLogsText().take(1500),
                    )
                }
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun flushPendingAsync() {
        scope.launch {
            val arr = readPendingArray()
            if (arr.length() == 0) return@launch
            val remaining = JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val res = api.reportBug(
                    category = item.optString("category", "crash"),
                    message = item.optString("message", "Unknown error"),
                    stackTrace = item.optString("stackTrace", ""),
                    appVersion = item.optString("appVersion", appVersionName),
                    deviceModel = item.optString("deviceModel", deviceModel),
                    androidVersion = item.optString("androidVersion", androidVersion),
                    extra = item.optString("extra", ""),
                )
                if (res.isFailure) {
                    remaining.put(item)
                }
            }
            prefs.edit().putString(KEY_PENDING, remaining.toString()).apply()
        }
    }

    fun reportErrorAsync(
        category: String,
        message: String,
        throwable: Throwable? = null,
        extra: String = "",
    ) {
        recordLog("[$category] $message")
        if (!config.autoBugReportEnabled) return
        val key = "$category|${message.take(80)}"
        val now = System.currentTimeMillis()
        val last = throttleMap[key] ?: 0L
        if (now - last < 60_000L) return
        throttleMap[key] = now

        val stack = if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            sw.toString().take(6000)
        } else {
            ""
        }
        val mergedExtra = buildString {
            if (extra.isNotBlank()) appendLine(extra)
            append(getRecentLogsText())
        }.take(1800)

        scope.launch {
            val res = api.reportBug(
                category = category,
                message = message,
                stackTrace = stack,
                appVersion = appVersionName,
                deviceModel = deviceModel,
                androidVersion = androidVersion,
                extra = mergedExtra,
            )
            if (res.isFailure) {
                enqueuePending(category, message, stack, mergedExtra)
            }
        }
    }

    suspend fun submitManual(
        category: String,
        message: String,
        includeLogs: Boolean,
    ): Result<String> {
        val clean = message.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("请填写问题描述"))
        val extra = if (includeLogs) getRecentLogsText().take(1800) else ""
        val res = api.reportBug(
            category = category,
            message = clean,
            stackTrace = "",
            appVersion = appVersionName,
            deviceModel = deviceModel,
            androidVersion = androidVersion,
            extra = extra,
        )
        return res.onSuccess {
            saveLastManualSummary("已登记：$clean")
        }
    }

    fun getLastManualSummary(): String = prefs.getString(KEY_LAST_MANUAL, "") ?: ""

    private fun saveLastManualSummary(text: String) {
        prefs.edit().putString(KEY_LAST_MANUAL, text).apply()
    }

    fun getPendingCount(): Int = readPendingArray().length()

    private fun readPendingArray(): JSONArray {
        val raw = prefs.getString(KEY_PENDING, null) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun enqueuePending(
        category: String,
        message: String,
        stackTrace: String,
        extra: String,
    ) {
        val arr = readPendingArray()
        val obj = JSONObject().apply {
            put("category", category)
            put("message", message.take(1500))
            put("stackTrace", stackTrace.take(6000))
            put("appVersion", appVersionName)
            put("deviceModel", deviceModel)
            put("androidVersion", androidVersion)
            put("extra", extra.take(1800))
        }
        val capped = JSONArray()
        val start = maxOf(0, arr.length() - 19)
        for (i in start until arr.length()) {
            capped.put(arr.get(i))
        }
        capped.put(obj)
        prefs.edit().putString(KEY_PENDING, capped.toString()).commit()
    }

    companion object {
        private const val KEY_PENDING = "pending_bugs_json"
        private const val KEY_LAST_MANUAL = "last_manual_bug_summary"
    }
}
