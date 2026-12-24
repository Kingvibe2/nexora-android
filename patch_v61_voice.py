# 1. Add lecture buffer & post-study drill window helpers to NexoraRulesEngine.kt
rules_path = "app/src/main/java/com/nexora/companion/NexoraRulesEngine.kt"
rules_src = open(rules_path, "r", encoding="utf-8").read()

helper_code = '''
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
'''

assert "fun evaluateApp(" in rules_src
rules_src = rules_src.replace("    fun evaluateApp(", helper_code + "\n    fun evaluateApp(", 1)
open(rules_path, "w", encoding="utf-8").write(rules_src)

# 2. Update NexoraVoiceAnnouncer.kt with Lecture Auto-Mute queue + Post-Study Audio Mistake Drills
ann_path = "app/src/main/java/com/nexora/companion/NexoraVoiceAnnouncer.kt"
ann_src = open(ann_path, "r", encoding="utf-8").read()

old_fields = '    private var lastBlockSpokenMs = 0L'
new_fields = '''    private var lastBlockSpokenMs = 0L
    private var lastSpokenHash = 0
    private var lastSpokenMs = 0L
    private var lastDrillWindowKey = ""
    private val queuedLectureMessages = mutableListOf<String>()'''
assert old_fields in ann_src
ann_src = ann_src.replace(old_fields, new_fields, 1)

old_speak_check = '        if (!urgent && isQuietSleepHours(eat)) return'
new_speak_check = '''        if (!urgent && isQuietSleepHours(eat)) return
        if (!urgent && NexoraRulesEngine.getActiveLectureName(eat) != null) {
            synchronized(queuedLectureMessages) {
                if (clean !in queuedLectureMessages && queuedLectureMessages.size < 5) {
                    queuedLectureMessages.add(clean)
                }
            }
            return
        }'''
assert old_speak_check in ann_src
ann_src = ann_src.replace(old_speak_check, new_speak_check, 1)

old_tick_end = '        val routine = NexoraRulesEngine.getRoutineGuidanceSlot(eat)'
new_tick_end = '''        if (NexoraRulesEngine.getActiveLectureName(eat) == null) {
            val flushed = synchronized(queuedLectureMessages) {
                val copy = queuedLectureMessages.toList()
                queuedLectureMessages.clear()
                copy
            }
            if (flushed.isNotEmpty()) {
                speak(context, "Class ended. Queued updates: " + flushed.joinToString(". "), urgent = false, repeatTwice = false)
            }
        }
        if (NexoraRulesEngine.isPostStudyBreakWindow(eat)) {
            val drillKey = "${eat.toLocalDate()}_${eat.hour}_${eat.minute / 15}"
            if (lastDrillWindowKey != drillKey) {
                val items = NexoraSyncManager.getTwoMistakes(context)
                if (items.isNotEmpty()) {
                    lastDrillWindowKey = drillKey
                    val q = items[0]
                    speak(context, "Post-study break drill in ${q.topic}. Recall this question: ${q.question}", urgent = false, repeatTwice = true)
                }
            }
        }
        val routine = NexoraRulesEngine.getRoutineGuidanceSlot(eat)'''
assert old_tick_end in ann_src
ann_src = ann_src.replace(old_tick_end, new_tick_end, 1)

open(ann_path, "w", encoding="utf-8").write(ann_src)
print("ANDROID_V61_VOICE_OK")
