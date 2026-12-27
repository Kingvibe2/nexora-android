package com.nexora.companion

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NexoraTelegramVoiceListener : NotificationListenerService() {
    companion object {
        private var lastHash = 0
        private var lastMs = 0L
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString() ?: ""
        val text = extras.getCharSequence("android.bigText")?.toString()
            ?: extras.getCharSequence("android.text")?.toString() ?: ""
        val raw = "$title. $text"

        if (!title.contains("NEXORA", ignoreCase = true) && !raw.contains("NEXORA", ignoreCase = true)) return
        if (raw.contains("Nexora Companion Status", ignoreCase = true)) return

        val noUrls = raw
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("www\\.\\S+"), "")
            .replace(Regex("\\b[A-Za-z0-9_-]{24,}\\b"), "")
            .replace(Regex("Source:\\s*$", RegexOption.IGNORE_CASE), "")

        val sb = StringBuilder()
        for (ch in noUrls) {
            if (ch.code in 32..126) sb.append(ch) else sb.append(' ')
        }
        val clean = sb.toString().trim().split(" ").filter { it.isNotEmpty() }.joinToString(" ")
        if (clean.isBlank()) return

        val now = System.currentTimeMillis()
        val h = clean.lowercase().hashCode()
        if (h == lastHash && (now - lastMs) < 60_000L) return
        lastHash = h
        lastMs = now

        NexoraVoiceAnnouncer.speak(applicationContext, clean, urgent = false, repeatTwice = true)
    }
}
