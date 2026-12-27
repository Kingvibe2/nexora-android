package com.nexora.companion

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

object NexoraRulesEngine {

    private const val PREFS_NAME = "nexora_prefs"
    private const val KEY_OVERRIDE_UNTIL = "override_until_ms"
    private const val KEY_OVERRIDE_COUNT = "override_count_today"
    private const val KEY_OVERRIDE_DAY = "override_day_key"
    private const val KEY_LAST_ALERT_LEVEL = "last_alert_level"
    private const val KEY_LIVE_USED_SEC = "live_used_sec"
    private const val KEY_LIVE_USED_DAY = "live_used_day"
    private val EAT_ZONE: ZoneId = ZoneId.of("Africa/Addis_Ababa")

    const val DAILY_ALLOWANCE_SECONDS = 3600L
    const val MAX_DAILY_OVERRIDES = 3
    private val ALL_DAY_FILM_VIDEO_PACKAGES = setOf("org.videolan.vlc","com.mxtech.videoplayer.ad","com.mxtech.videoplayer.pro","com.inshot.player","com.kmplayer","com.bsplayer.bspandroid.free","com.netflix.mediaclient","com.amazon.avod.thirdpartyclient","com.disney.disneyplus","com.google.android.videos","com.plexapp.android","tv.twitch.android.app","com.nst.iptvsmarterstvbox")
  private val CONTROLLED_PACKAGES = setOf(
      "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go",
      "com.ss.android.ugc.trill.go", "com.tiktok.lite.go", "com.ss.android.ugc.trill",
      "com.facebook.katana", "com.facebook.lite", "com.facebook.mlite", "com.facebook.orca",
      "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona",
      "com.snapchat.android", "com.twitter.android", "com.twitter.android.lite",
      "com.reddit.frontpage", "com.pinterest", "com.pinterest.twa",
      "video.like", "video.like.lite", "com.kwai.bulldog", "sg.bigo.live", "sg.bigo.live.lite",
      "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
      "org.telegram.plus", "tw.nekomimi.nekogram", "app.nicegram", "nekox.messenger",
      "com.google.android.youtube", "com.google.android.apps.youtube.music",
      "com.google.android.apps.youtube.kids", "com.google.android.apps.youtube.mango",
      "app.revanced.android.youtube", "com.vanced.android.youtube", "org.schabi.newpipe"
  )

    private val MEDIA_STUDY_BLOCKED = setOf(
        "com.spotify.music", "com.sec.android.app.music", "com.sec.android.app.videoplayer",
        "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro", "org.videolan.vlc",
        "com.google.android.apps.youtube.music", "com.audiomack", "com.boomplay.music"
    )

    private val OVERNIGHT_ALLOWED_EXACT = setOf(
        "com.nexora.companion", "com.google.android.gm", "com.microsoft.office.outlook",
        "com.samsung.android.dialer", "com.android.dialer", "com.google.android.dialer",
        "com.android.server.telecom", "com.android.incallui", "com.samsung.android.incallui",
        "com.android.phone", "com.android.emergency", "com.sec.android.app.launcher",
        "com.android.settings", "com.android.systemui"
    )

    private val ALWAYS_SAFE_SYSTEM = setOf(
        "com.nexora.companion", "com.sec.android.app.launcher", "com.android.settings", "com.android.systemui",
        "com.samsung.android.dialer", "com.android.dialer", "com.google.android.dialer",
        "com.android.server.telecom", "com.android.incallui", "com.samsung.android.incallui",
        "com.android.phone", "com.android.emergency", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.samsung.android.permissioncontroller"
    )

    data class BlockDecision(val blocked: Boolean, val reasonTitle: String, val reasonDetail: String)

    fun nowEat(): ZonedDateTime = ZonedDateTime.now(EAT_ZONE)

    fun formatEthiopianTime(eat: ZonedDateTime = nowEat()): String {
        val lcHour24 = (eat.hour + 18) % 24
        val isPmLc = lcHour24 >= 12
        var hour12 = lcHour24 % 12
        if (hour12 == 0) hour12 = 12
        val suffix = if (isPmLc) "PM LC" else "AM L"
        return String.format("%d:%02d %s", hour12, eat.minute, suffix)
    }

    fun isOvernightStrictLock(eat: ZonedDateTime = nowEat()): Boolean {
        val mins = eat.hour * 60 + eat.minute
        return mins >= 22 * 60 || mins < (5 * 60 + 45)
    }

    
    fun saveSyncedLectures(context: Context, dayStr: String, lecturesJson: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("synced_lectures_day", dayStr)
            .putString("synced_lectures_json", lecturesJson)
            .apply()
    }

    fun getSyncedLectureName(context: Context, eat: ZonedDateTime = nowEat()): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayStr = eat.toLocalDate().toString()
        if (prefs.getString("synced_lectures_day", "") != todayStr) return null
        val raw = prefs.getString("synced_lectures_json", "") ?: return null
        if (raw.isBlank()) return null
        return try {
            val arr = org.json.JSONArray(raw)
            val m = eat.hour * 60 + eat.minute
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val sm = obj.optInt("start_min", -1)
                val em = obj.optInt("end_min", -1)
                if (m in sm until em) return obj.optString("name", "Scheduled Session")
            }
            ""
        } catch (_: Exception) {
            null
        }
    }

    fun getActiveLectureName(eat: ZonedDateTime = nowEat()): String? {
        val m = eat.hour * 60 + eat.minute
        fun r(a: Int, b: Int, c: Int, d: Int) = m in (a * 60 + b) until (c * 60 + d)
        return when (eat.dayOfWeek) {
            DayOfWeek.MONDAY -> when { r(8,20,11,0) -> "Communicative English Skills I (FLEn1011, Periods 1-3)"; r(13,30,16,10) -> "General Psychology (Psyc1011, Periods 5-7)"; else -> null }
            DayOfWeek.TUESDAY -> when { r(8,20,10,5) -> "General Physics Tutorial (Phys1011, T1-2)"; r(13,30,15,15) -> "Physical Fitness (SpSc1011, Periods 5-6, Room B2R1)"; else -> null }
            DayOfWeek.WEDNESDAY -> when { r(8,20,11,0) -> "Mathematics for Natural Sciences (Math1011, Periods 1-3, Room B2R9)"; r(13,30,16,10) -> "Geography of Ethiopia & the Horn (GeES1011, Periods 5-7)"; else -> null }
            DayOfWeek.THURSDAY -> when { r(8,20,11,0) -> "General Physics (Phys1011, Periods 1-3)"; r(13,30,16,10) -> "Critical Thinking (LoCT1011, Periods 5-7)"; else -> null }
            DayOfWeek.FRIDAY -> when { r(13,30,15,15) -> "Moral and Civic Education (MCiE1012, Periods 5-6)"; r(15,20,17,5) -> "Mathematics Tutorial (Math1011, T7-8, Room B2R9)"; else -> null }
            else -> null
        }
    }
    fun getFreeAcademicPeriodPrompt(eat: ZonedDateTime = nowEat()): Pair<String, String>? {
        if (getActiveLectureName(eat) != null || eat.dayOfWeek == DayOfWeek.SATURDAY || eat.dayOfWeek == DayOfWeek.SUNDAY) return null
        val m = eat.hour * 60 + eat.minute
        return when {
            m in (8*60+20) until (12*60) -> "FREE_AM" to "Hey Belay, you have a free morning period right now. Take a quick breather, review today's lecture notes, or solve a few practice questions while entertainment stays locked."
            m in (13*60+30) until (17*60+5) -> "FREE_PM" to "Hey Belay, enjoy your free afternoon period! Use this quiet gap to review your notes or get ahead on your tasks."
            else -> null
        }
    }
    fun isAcademicDaytimeWindow(eat: ZonedDateTime = nowEat()): Boolean {
        if (eat.dayOfWeek == DayOfWeek.SATURDAY || eat.dayOfWeek == DayOfWeek.SUNDAY) return false
        val m = eat.hour * 60 + eat.minute
        return (m in (8*60+20) until (12*60)) || (m in (13*60+30) until (17*60+5))
    }
    fun getActiveStudyBlockName(eat: ZonedDateTime = nowEat()): String? {
        val m = eat.hour * 60 + eat.minute
        return when {
            m in (6*60) until (7*60) -> "Morning Main Study Block (12:00-1:00 AM LC)"
            m in (7*60) until (8*60) -> "Morning Active Recall Block (1:00-2:00 AM LC)"
            m in (18*60) until (19*60+15) -> "Evening Focused Study 2A (12:00-1:15 PM LC)"
            m in (19*60+30) until (20*60+30) -> "Evening Practice & Review 2B (1:30-2:30 PM LC)"
            else -> null
        }
    }
    fun getRoutineGuidanceSlot(eat: ZonedDateTime = nowEat()): Pair<String, String>? {
        if (isOvernightStrictLock(eat) || getActiveLectureName(eat) != null) return null
        val m = eat.hour * 60 + eat.minute
        return when {
            m in (6*60) until (7*60) -> "STD_MAIN" to "Good morning Belay! It's time to wake up and lock in for your morning main study block. Work on today's top priority subject and solve problems independently. You've got this!"
            m in (7*60) until (8*60) -> "STD_RECALL" to "Hey Belay, active recall hour is on! Close your notes and test what you remember—formulas, definitions, and key concepts."
            m in (12*60) until (13*60+30) -> "LUNCH" to "Hey Belay, solid morning work! Enjoy your lunch break until 7:30 LC, eat well, and recharge your energy."
            m in (17*60+5) until (18*60) -> "DINNER" to "Hey Belay, your dinner window is open until 12:00 PM local time. Rest your mind, eat a good meal, and get ready for tonight's study session."
            m in (18*60) until (19*60+15) -> "STD_2A" to "Good evening Belay! Your focused study block has started. Dive into your second priority subject and work through problems on your own."
            m in (19*60+15) until (19*60+30) -> "BREAK_15" to "Nice focus, Belay! Take a 15-minute break, stretch, and rest your eyes before practice questions."
            m in (19*60+30) until (20*60+30) -> "STD_2B" to "Alright Belay, evening practice block is here! Solve questions, circle any tricky mistakes, and master your weak areas."
            m in (20*60+30) until (21*60) -> "WIND_DOWN" to "Great work today, Belay! Your study blocks are complete. Pack your bag for tomorrow, wind down, and get some well-earned sleep."
            else -> null
        }
    }
    fun isAllDayBlockedFilmApp(context: Context, packageName: String): Boolean {
        if (ALL_DAY_FILM_VIDEO_PACKAGES.contains(packageName)) return true
        return try { val info = context.packageManager.getApplicationInfo(packageName, 0); info.category == ApplicationInfo.CATEGORY_VIDEO } catch (_: PackageManager.NameNotFoundException) { false }
    }
    fun isControlledEntertainmentApp(context: Context, packageName: String): Boolean {
        val lower = packageName.lowercase()
        if (lower == "web.entertainment.browser") return true
    val blockedKeywords = listOf(
        "tiktok", "musically", "ugc.trill", "ugc.aweme",
        "facebook", "fb.lite", "mlite", "instagram", "barcelona",
        "snapchat", "twitter", "reddit", "pinterest",
        "netflix", "twitch", "kwai", "likee", "bigo",
        "youtube", "newpipe", "revanced", "vanced",
        "telegram", "challegram", "nekogram", "nicegram"
    )
    if (CONTROLLED_PACKAGES.contains(packageName) || blockedKeywords.any { lower.contains(it) }) return true
    return try {
      val pm = context.packageManager
      val info = pm.getApplicationInfo(packageName, 0)
      val appLabel = pm.getApplicationLabel(info).toString().lowercase().trim()
      val blockedLabels = listOf(
          "tiktok", "tik tok", "facebook", "f lite", "fb lite", "messenger",
          "instagram", "threads", "snapchat", "twitter", "reddit", "pinterest",
          "youtube", "newpipe", "netflix", "twitch", "likee", "snackvideo", "bigo",
          "telegram", "telegram x", "plus messenger", "nekogram", "nicegram"
      )
      if (blockedLabels.any { appLabel == it || appLabel.contains(it) }) return true
      info.category == ApplicationInfo.CATEGORY_GAME ||
          info.category == ApplicationInfo.CATEGORY_VIDEO ||
          (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    } catch (_: PackageManager.NameNotFoundException) {
      false
    }
    }

    private var lastActivePkg: String = ""
    private var lastActiveMonoMs: Long = 0L

    fun onForegroundHeartbeat(context: Context, packageName: String, isScreenUnlocked: Boolean) {
        val nowMono = android.os.SystemClock.elapsedRealtime()
        if (!isScreenUnlocked || packageName.isBlank() || isEmergencyOverrideActive(context) || !isControlledEntertainmentApp(context, packageName)) {
            lastActivePkg = ""
            lastActiveMonoMs = 0L
            return
        }
        if (lastActivePkg == packageName && lastActiveMonoMs > 0L) {
            val deltaMs = (nowMono - lastActiveMonoMs).coerceIn(0L, 10_000L)
            if (deltaMs >= 1000L) {
                val addSec = deltaMs / 1000L
                lastActiveMonoMs += addSec * 1000L
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val daykey = nowEat().minusHours(6).toLocalDate().toString()
                val prev = if (prefs.getString(KEY_LIVE_USED_DAY, "") == daykey) prefs.getLong(KEY_LIVE_USED_SEC, 0L) else 0L
                prefs.edit().putString(KEY_LIVE_USED_DAY, daykey).putLong(KEY_LIVE_USED_SEC, prev + addSec).apply()
            }
        } else {
            lastActivePkg = packageName
            lastActiveMonoMs = nowMono
        }
    }

    fun getUsedAllowanceSecondsToday(context: Context): Long {
        val now = nowEat()
        var resetTime = now.withHour(6).withMinute(0).withSecond(0).withNano(0)
        if (now.isBefore(resetTime)) resetTime = resetTime.minusDays(1)
        val resetMs = resetTime.toInstant().toEpochMilli()
        val endMs = now.toInstant().toEpochMilli()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val daykey = now.minusHours(6).toLocalDate().toString()
        val liveSec = if (prefs.getString(KEY_LIVE_USED_DAY, "") == daykey) prefs.getLong(KEY_LIVE_USED_SEC, 0L) else 0L

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return liveSec
        val events = usm.queryEvents(resetMs - 2 * 3600_000L, endMs)
        val event = UsageEvents.Event()
        val activeStarts = mutableMapOf<String, Long>()
        var totalMs = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val pkgName = event.packageName ?: continue
                    if (isControlledEntertainmentApp(context, pkgName)) {
                        if (!activeStarts.containsKey(pkgName)) activeStarts[pkgName] = maxOf(ts, resetMs)
                    } else {
                        val it = activeStarts.iterator()
                        while (it.hasNext()) {
                            val e = it.next()
                            if (ts > e.value) totalMs += (ts - e.value)
                            it.remove()
                        }
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val pkgName = event.packageName ?: continue
                    val started = activeStarts.remove(pkgName)
                    if (started != null && ts > started) totalMs += (ts - started)
                }
                16, 26 -> {
                    val it = activeStarts.iterator()
                    while (it.hasNext()) {
                        val e = it.next()
                        if (ts > e.value) totalMs += (ts - e.value)
                        it.remove()
                    }
                }
            }
        }
        for ((_, started) in activeStarts) if (endMs > started) totalMs += (endMs - started)
        return maxOf(totalMs / 1000L, liveSec)
    }

    fun getBonusSecondsToday(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = nowEat().minusHours(6).toLocalDate().toString()
        return if (prefs.getString("bonus_day", "") == dayKey) prefs.getLong("bonus_sec", 0L) else 0L
    }

    fun addBonusMinutesToday(context: Context, minutes: Int) {
        if (minutes <= 0) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = nowEat().minusHours(6).toLocalDate().toString()
        val cur = if (prefs.getString("bonus_day", "") == dayKey) prefs.getLong("bonus_sec", 0L) else 0L
        prefs.edit().putString("bonus_day", dayKey).putLong("bonus_sec", cur + minutes * 60L).apply()
    }

    fun getRemainingAllowanceSeconds(context: Context): Long = (DAILY_ALLOWANCE_SECONDS + getBonusSecondsToday(context) - getUsedAllowanceSecondsToday(context)).coerceAtLeast(0L)

    fun isEmergencyOverrideActive(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return System.currentTimeMillis() < prefs.getLong(KEY_OVERRIDE_UNTIL, 0L)
    }

    fun getOverrideRemainingSeconds(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ((prefs.getLong(KEY_OVERRIDE_UNTIL, 0L) - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    }

    fun canUseEmergencyOverride(context: Context): Boolean = getOverridesTodayCount(context) < MAX_DAILY_OVERRIDES
    fun activateEmergencyOverride(context: Context): Boolean {
        if (!canUseEmergencyOverride(context)) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = nowEat().minusHours(6).toLocalDate().toString()
        val count = if (prefs.getString(KEY_OVERRIDE_DAY, "") == dayKey) prefs.getInt(KEY_OVERRIDE_COUNT, 0) + 1 else 1
        prefs.edit().putLong(KEY_OVERRIDE_UNTIL, System.currentTimeMillis() + 5 * 60 * 1000L).putString(KEY_OVERRIDE_DAY, dayKey).putInt(KEY_OVERRIDE_COUNT, count).apply()
        return true
    }

    fun getOverridesTodayCount(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = nowEat().minusHours(6).toLocalDate().toString()
        return if (prefs.getString(KEY_OVERRIDE_DAY, "") == dayKey) prefs.getInt(KEY_OVERRIDE_COUNT, 0) else 0
    }

    fun shouldFireCountdownAlert(context: Context, remainingSeconds: Long): Int? {
        val matched = listOf(600, 300, 60, 20, 0).firstOrNull { remainingSeconds <= it } ?: return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = nowEat().minusHours(6).toLocalDate().toString()
        val stateKey = "$dayKey:$matched"
        if (prefs.getString(KEY_LAST_ALERT_LEVEL, "") == stateKey) return null
        prefs.edit().putString(KEY_LAST_ALERT_LEVEL, stateKey).apply()
        return matched
    }


    fun isLectureOrWalkBuffer(eat: ZonedDateTime = nowEat()): Boolean {
        if (getActiveLectureName(eat) != null) return true
        val m = eat.hour * 60 + eat.minute
        fun b(h1: Int, m1: Int, h2: Int, m2: Int) = m in (h1 * 60 + m1 - 15) until (h2 * 60 + m2 + 15)
        return when (eat.dayOfWeek) {
            DayOfWeek.MONDAY -> b(8, 20, 11, 0) || b(13, 30, 16, 10)
            DayOfWeek.TUESDAY -> b(8, 20, 10, 5) || b(13, 30, 15, 15)
            DayOfWeek.WEDNESDAY -> b(8, 20, 11, 0) || b(13, 30, 16, 10)
            DayOfWeek.THURSDAY -> b(8, 20, 11, 0) || b(13, 30, 16, 10)
            DayOfWeek.FRIDAY -> b(13, 30, 15, 15) || b(15, 20, 17, 5)
            else -> false
        }
    }

    fun isPostStudyBreakWindow(eat: ZonedDateTime = nowEat()): Boolean {
        if (isOvernightStrictLock(eat) || isLectureOrWalkBuffer(eat) || getActiveStudyBlockName(eat) != null) return false
        val m = eat.hour * 60 + eat.minute
        return (m in (8 * 60) until (8 * 60 + 5)) ||
               (m in (19 * 60 + 15) until (19 * 60 + 30)) ||
               (m in (20 * 60 + 30) until (21 * 60))
    }

    fun evaluateApp(context: Context, packageName: String): BlockDecision {
        if (isEmergencyOverrideActive(context)) return BlockDecision(false, "", "")
        val eat = nowEat()
        val isInstaller = packageName.contains("packageinstaller")
        val isTamperPkg = packageName == "com.android.settings" || isInstaller
        if (isTamperPkg) {
            val lec = getSyncedLectureName(context, eat)?.ifEmpty { null } ?: getActiveLectureName(eat)
            val std = getActiveStudyBlockName(eat)
            val noTime = !isInstaller && getRemainingAllowanceSeconds(context) <= 0L
            if (lec != null || std != null || noTime || isOvernightStrictLock(eat)) {
                return BlockDecision(true, "ANTI-TAMPER PROTECTION", "Settings & Uninstaller are locked during active restrictions or 0m allowance.")
            }
        }
        if (ALWAYS_SAFE_SYSTEM.contains(packageName)) return BlockDecision(false, "", "")
        if (isOvernightStrictLock(eat)) {
            return if (OVERNIGHT_ALLOWED_EXACT.contains(packageName)) BlockDecision(false, "", "")
            else BlockDecision(true, "OVERNIGHT STRICT LOCK (4:00 PM – 11:45 AM LC)", "Only ordinary calls, emergency calls, Gmail, and Outlook are permitted right now.")
        }
        val activeLecture = getSyncedLectureName(context, eat)?.ifEmpty { null } ?: getActiveLectureName(eat)
        if (isAcademicDaytimeWindow(eat) && (isControlledEntertainmentApp(context, packageName) || MEDIA_STUDY_BLOCKED.contains(packageName))) {
            val detail = if (activeLecture != null) "$activeLecture is in session. Entertainment and media apps are locked." else "Free period during academic hours (2:20-11:05 LC). Use this time for review or other work—entertainment stays locked."
            return BlockDecision(true, "ACADEMIC DAYTIME LOCK ACTIVE", detail)
        }
        val activeStudy = getActiveStudyBlockName(eat)
        if (activeStudy != null && (isControlledEntertainmentApp(context, packageName) || MEDIA_STUDY_BLOCKED.contains(packageName))) {
            return BlockDecision(true, "STRICT STUDY MODE ACTIVE", "$activeStudy is active. Entertainment and music/video players are locked.")
        }
        if (isControlledEntertainmentApp(context, packageName) && getRemainingAllowanceSeconds(context) <= 0L) {
            return BlockDecision(true, "DAILY 60-MINUTE ALLOWANCE EXHAUSTED", "All 6 controlled entertainment apps are locked until 12:00 AM LC (6:00 AM EAT).")
        }
        return BlockDecision(false, "", "")
    }
}
