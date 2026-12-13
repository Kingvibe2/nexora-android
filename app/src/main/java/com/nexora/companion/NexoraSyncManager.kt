package com.nexora.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NexoraSyncManager {
    private const val PREFS = "nexora_sync_prefs"
    private const val KEY_URL = "render_url"
    private const val KEY_SECRET = "companion_secret"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val KEY_LAST_TS = "last_ts"
    private const val KEY_MISTAKES = "cached_mistakes"
    private const val KEY_SOLVED_IDS = "solved_mistake_ids"

    data class MistakeItem(val id: Int, val topic: String, val question: String)

    fun getTwoMistakes(ctx: Context): List<MistakeItem> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MISTAKES, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val out = mutableListOf<MistakeItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            out.add(MistakeItem(obj.getInt("id"), obj.optString("topic", "Review"), obj.getString("question")))
            if (out.size == 2) break
        }
        return out
    }

    fun markMistakesSolved(ctx: Context, ids: List<Int>) {
        if (ids.isEmpty()) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cached = JSONArray(prefs.getString(KEY_MISTAKES, "[]") ?: "[]")
        val kept = JSONArray()
        for (i in 0 until cached.length()) {
            val obj = cached.getJSONObject(i)
            if (obj.getInt("id") !in ids) kept.put(obj)
        }
        val solved = JSONArray(prefs.getString(KEY_SOLVED_IDS, "[]") ?: "[]")
        ids.forEach { solved.put(it) }
        prefs.edit().putString(KEY_MISTAKES, kept.toString()).putString(KEY_SOLVED_IDS, solved.toString()).apply()
        syncNow(ctx, null, null)
    }

    fun getUrl(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URL, "") ?: ""

    fun getSecret(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SECRET, "nexora-bdu-2026") ?: "nexora-bdu-2026"

    fun getLastSync(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_SYNC, "Not configured") ?: "Not configured"

    fun saveConfig(ctx: Context, url: String, secret: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, url.trim().trimEnd('/'))
            .putString(KEY_SECRET, secret.trim())
            .apply()
    }

    fun maybeSync(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastTs = prefs.getLong(KEY_LAST_TS, 0L)
        if (System.currentTimeMillis() - lastTs >= 10 * 60 * 1000L) {
            syncNow(ctx, null, null)
        }
    }

    fun syncNow(ctx: Context, tamperAlert: String?, onDone: ((String) -> Unit)?) {
        val baseUrl = getUrl(ctx)
        if (baseUrl.isBlank()) {
            onDone?.invoke("Set Render URL first")
            return
        }
        Thread {
            try {
                val appCtx = ctx.applicationContext
                val eat = NexoraRulesEngine.nowEat()
                val rem = NexoraRulesEngine.getRemainingAllowanceSeconds(appCtx)
                val used = (3600L - rem).coerceAtLeast(0L)
                val overrides = NexoraRulesEngine.getOverridesTodayCount(appCtx)
                val state = when {
                    NexoraRulesEngine.getActiveLectureName(eat) != null -> "Lecture: ${NexoraRulesEngine.getActiveLectureName(eat)}"
                    NexoraRulesEngine.getActiveStudyBlockName(eat) != null -> "Study: ${NexoraRulesEngine.getActiveStudyBlockName(eat)}"
                    else -> "Daytime Window"
                }
                val payload = JSONObject().apply {
                    put("remaining_sec", rem.toInt())
                    put("used_sec", used.toInt())
                    put("state", state)
                    put("overrides_today", overrides.toInt())
                    if (!tamperAlert.isNullOrBlank()) put("tamper_alert", tamperAlert)
                    val sr = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SOLVED_IDS, "[]") ?: "[]"
                    val sa = JSONArray(sr)
                    if (sa.length() > 0) put("solved_mistake_ids", sa)
                }
                val cleanBase = baseUrl.trim().trimEnd('/').replace("http://", "https://")
                var targetUrl = "$cleanBase/api/companion/sync"
                var conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Nexora-Secret", getSecret(appCtx))
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                var code = conn.responseCode
                if (code == 307 || code == 308) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        targetUrl = if (loc.startsWith("http")) loc else "$cleanBase$loc"
                        conn.disconnect()
                        conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                            doOutput = true
                            connectTimeout = 15000
                            readTimeout = 15000
                        }
                        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                        code = conn.responseCode
                    }
                }
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText() ?: ""
                if (code in 200..299) {
                    val json = JSONObject(body)
                    val bonusMin = json.optInt("bonus_minutes", 0)
                    val ma = json.optJSONArray("mistakes")
                    val ed = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    if (ma != null) ed.putString(KEY_MISTAKES, ma.toString())
                    ed.putString(KEY_SOLVED_IDS, "[]").apply()
                    if (bonusMin > 0) {
                        val todayKey = "used_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        val sp = appCtx.getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)
                        val curUsed = sp.getLong(todayKey, 0L)
                        sp.edit().putLong(todayKey, (curUsed - bonusMin * 60L).coerceAtLeast(0L)).apply()
                    }
                    val stamp = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
                    val statusMsg = if (bonusMin > 0) "Synced at $stamp (+${bonusMin}m bonus applied)" else "Synced at $stamp"
                    appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_LAST_SYNC, statusMsg)
                        .putLong(KEY_LAST_TS, System.currentTimeMillis())
                        .apply()
                    onDone?.invoke(statusMsg)
                } else {
                    onDone?.invoke("Sync failed (HTTP $code)")
                }
            } catch (e: Exception) {
                onDone?.invoke("Offline (${e.javaClass.simpleName})")
            }
        }.start()
    }
}
