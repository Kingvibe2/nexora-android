package com.nexora.companion

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NexoraTelegramVoiceListener : NotificationListenerService() {
    companion object {
        private var lastHash = 0
        private var lastMs = 0L
        private val TELEGRAM_PKGS = setOf(
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "org.thunderdog.challegram"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!TELEGRAM_PKGS.contains(sbn.packageName)) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val raw = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (raw.isBlank()) return
        if (!title.contains("NEXORA", ignoreCase = true) && !raw.contains("NEXORA", ignoreCase = true)) return
        if (raw.contains("Nexora Companion Status", ignoreCase = true)) return

        val sb = StringBuilder()
        for (ch in raw) {
            if (ch.code in 32..126) sb.append(ch) else sb.append(' ')
        }
        val clean = sb.toString().trim().split(" ").filter { it.isNotEmpty() }.joinToString(" ")
        if (clean.isBlank()) return

        val now = System.currentTimeMillis()
        if (clean.hashCode() == lastHash && (now - lastMs) < 30_000L) return
        lastHash = clean.hashCode()
        lastMs = now

        NexoraVoiceAnnouncer.speak(applicationContext, clean, urgent = false, repeatTwice = true)
    }
}
