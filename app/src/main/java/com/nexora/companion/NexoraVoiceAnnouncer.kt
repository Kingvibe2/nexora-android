package com.nexora.companion

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.time.ZonedDateTime
import java.util.Locale

object NexoraVoiceAnnouncer {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingMessage: String? = null
    private var pendingRepeat: Boolean = true
    private var lastStateKey = ""
    private var lastApproachKey = ""
    private var lastRoutineSlotKey = ""
    private var lastBlockSpokenMs = 0L
    private var lastSpokenHash = 0
    private var lastSpokenMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    private var initStartedMs = 0L

    fun init(ctx: Context) {
        if (tts != null && ready) return
        val now = System.currentTimeMillis()
        if (tts != null && (now - initStartedMs) < 4000L) return
        initStartedMs = now
        mainHandler.post {
            if (tts != null && ready) return@post
            try { tts?.shutdown() } catch (_: Exception) {}
            tts = null
            ready = false
            tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.0f)
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                ready = true
                    pendingMessage?.let { queued ->
                        val rep = pendingRepeat
                        pendingMessage = null
                        speakNow(queued, rep)
                    }
            } else {
                tts = null
                ready = false
            }
        }
        }
    }

    private fun isQuietSleepHours(eat: ZonedDateTime): Boolean {
        val m = eat.hour * 60 + eat.minute
        return m >= 22 * 60 + 30 || m < 5 * 60 + 30
    }

    fun speak(ctx: Context, message: String, urgent: Boolean = false, repeatTwice: Boolean = true) {
        val cleanMsg = message
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("www\\.\\S+"), "")
            .replace(Regex("\\b[A-Za-z0-9_-]{24,}\\b"), "")
            .replace(Regex("Source:\\s*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanMsg.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val msgHash = cleanMsg.lowercase().hashCode()
        if (msgHash == lastSpokenHash && (nowMs - lastSpokenMs) < 30_000L) return
        lastSpokenHash = msgHash
        lastSpokenMs = nowMs
        val forceTwice = true
        init(ctx)
        val eat = NexoraRulesEngine.nowEat()
        if (!urgent && isQuietSleepHours(eat)) return
        mainHandler.post {
            try {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am != null && am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    am.setStreamVolume(AudioManager.STREAM_ALARM, (maxVol * 0.8).toInt().coerceAtLeast(1), 0)
                }
            } catch (_: Exception) {}
            try {
                val tone = if (urgent) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK
                val tg = ToneGenerator(AudioManager.STREAM_ALARM, 95)
                tg.startTone(tone, 320)
                mainHandler.postDelayed({ try { tg.release() } catch (_: Exception) {} }, 400L)
            } catch (_: Exception) {}
            if (ready && tts != null) {
                mainHandler.postDelayed({ speakNow(cleanMsg, forceTwice) }, 380L)
            } else {
                pendingMessage = cleanMsg
                pendingRepeat = forceTwice
            }
        }
    }

    private fun speakNow(message: String, repeatTwice: Boolean) {
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
        }
        tts?.speak(message, TextToSpeech.QUEUE_ADD, params, "nexora_1_${System.currentTimeMillis()}")
        if (repeatTwice) {
            tts?.playSilentUtterance(1100L, TextToSpeech.QUEUE_ADD, "nexora_pause_${System.currentTimeMillis()}")
            tts?.speak("Again: $message", TextToSpeech.QUEUE_ADD, params, "nexora_2_${System.currentTimeMillis()}")
        }
    }

    fun onBlockTriggered(ctx: Context, title: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockSpokenMs < 15_000L) return
        lastBlockSpokenMs = now
        val clean = title.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
        speak(ctx, "Blocked. $clean.", urgent = true, repeatTwice = false)
    }

    fun tickSchedule(ctx: Context) {
        init(ctx)
        val eat = NexoraRulesEngine.nowEat()
        val lec = NexoraRulesEngine.getActiveLectureName(eat)
        val std = NexoraRulesEngine.getActiveStudyBlockName(eat)
        val overnight = NexoraRulesEngine.isOvernightStrictLock()

        val freeGap = NexoraRulesEngine.getFreeAcademicPeriodPrompt(eat)
        val curKey = when {
            overnight -> "OVERNIGHT"
            lec != null -> "LEC:$lec"
            std != null -> "STD:$std"
            freeGap != null -> "GAP:${freeGap.first}"
            freeGap != null -> "GAP:${freeGap.first}"
            else -> "FREE"
        }

        if (lastStateKey.isEmpty()) {
            lastStateKey = curKey
        } else if (curKey != lastStateKey) {
            lastStateKey = curKey
            val msg = when {
                overnight -> "Overnight strict lock has started. Only Gmail, Outlook, and phone calls are allowed until morning."
                lec != null -> "Class started: $lec. Take your notebook and focus."
                freeGap != null -> freeGap.second
                std != null -> "Study block started: $std. Focus mode is active."
                else -> "Restricted block finished. Your daytime window is now open."
            }
            speak(ctx, msg, urgent = false, repeatTwice = true)
        }

        if (lec == null) {
            val flushed = synchronized(queuedLectureMessages) {
                val copy = queuedLectureMessages.toList()
                queuedLectureMessages.clear()
                copy
            }
            if (flushed.isNotEmpty()) {
                speak(ctx, "Class ended. Queued updates: " + flushed.joinToString(". "), urgent = false, repeatTwice = false)
            }
        }
        if (NexoraRulesEngine.isPostStudyBreakWindow(eat)) {
            val drillKey = "${eat.toLocalDate()}_${eat.hour}_${eat.minute / 15}"
            if (lastDrillWindowKey != drillKey) {
                val items = NexoraSyncManager.getTwoMistakes(ctx)
                if (items.isNotEmpty()) {
                    lastDrillWindowKey = drillKey
                    val q = items[0]
                    speak(ctx, "Post-study break drill in ${q.topic}. Recall this question: ${q.question}", urgent = false, repeatTwice = true)
                }
            }
        }
        if (lec == null) {
            val flushed = synchronized(queuedLectureMessages) {
                val copy = queuedLectureMessages.toList()
                queuedLectureMessages.clear()
                copy
            }
            if (flushed.isNotEmpty()) {
                speak(ctx, "Class ended. Queued updates: " + flushed.joinToString(". "), urgent = false, repeatTwice = false)
            }
        }
        if (NexoraRulesEngine.isPostStudyBreakWindow(eat)) {
            val drillKey = "${eat.toLocalDate()}_${eat.hour}_${eat.minute / 15}"
            if (lastDrillWindowKey != drillKey) {
                val items = NexoraSyncManager.getTwoMistakes(ctx)
                if (items.isNotEmpty()) {
                    lastDrillWindowKey = drillKey
                    val q = items[0]
                    speak(ctx, "Post-study break drill in ${q.topic}. Recall this question: ${q.question}", urgent = false, repeatTwice = true)
                }
            }
        }
        val rs = NexoraRulesEngine.getRoutineGuidanceSlot(eat)
        if (rs != null) { val dk = "${eat.toLocalDate()}:${rs.first}"; if (dk != lastRoutineSlotKey) { lastRoutineSlotKey = dk; speak(ctx, rs.second, urgent = false, repeatTwice = true) } }
        val in5 = eat.plusMinutes(5)
        val nextLec = NexoraRulesEngine.getActiveLectureName(in5)
        val nextStd = NexoraRulesEngine.getActiveStudyBlockName(in5)
        val nextOvernight = (in5.hour == 22 && in5.minute == 0)

        val approachKey = when {
            nextOvernight && !overnight -> "APP_OVERNIGHT"
            nextLec != null && nextLec != lec -> "APP_LEC:$nextLec"
            nextStd != null && nextStd != std -> "APP_STD:$nextStd"
            else -> ""
        }

        if (approachKey.isNotEmpty() && approachKey != lastApproachKey) {
            lastApproachKey = approachKey
            val msg = when {
                approachKey == "APP_OVERNIGHT" -> "5 minutes until overnight strict lock. Wrap up your tasks now."
                approachKey.startsWith("APP_LEC:") -> "5 minutes until lecture: $nextLec."
                else -> "5 minutes until study block: $nextStd."
            }
            speak(ctx, msg, urgent = false, repeatTwice = true)
        }
    }

    fun checkAllowanceVoiceWarning(ctx: Context, remainingSeconds: Long) {
        val lvl = NexoraRulesEngine.shouldFireCountdownAlert(ctx, remainingSeconds) ?: return
        val msg = when (lvl) { 600 -> "Leisure time warning. 10 minutes of entertainment allowance remaining today."; 300 -> "5 minutes of entertainment allowance left. Wrap up what you are doing."; 60 -> "Final warning. 1 minute of leisure time remaining before apps lock."; 20 -> "20 seconds of leisure time left."; 0 -> "Your 60-minute daily entertainment allowance is finished. Focus on your work."; else -> return }
        speak(ctx, msg, urgent = true, repeatTwice = (lvl == 300 || lvl == 0))
    }
    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
