package com.nexora.companion
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
class NexoraTelegramVoiceListener : NotificationListenerService() {
    companion object { private var h = 0; private var t = 0L; private val P = setOf("org.telegram.messenger","org.telegram.messenger.web","org.thunderdog.challegram") }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return; if (!P.contains(sbn.packageName)) return
        val e = sbn.notification?.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val raw = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (raw.isBlank() || (!title.contains("NEXORA", true) && !raw.contains("NEXORA", true)) || raw.contains("Nexora Companion Status", true)) return
        val clean = raw.replace(Regex("[^A-Za-z0-9 .,!?:;()'\"-]"), " ").replace(Regex("\s+"), " ").trim()
        val now = System.currentTimeMillis(); if (clean.isBlank() || (clean.hashCode() == h && now - t < 30000L)) return
        h = clean.hashCode(); t = now
        NexoraVoiceAnnouncer.speak(applicationContext, clean, urgent = false, repeatTwice = true)
    }
}
