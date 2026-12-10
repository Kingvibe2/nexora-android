package com.nexora.companion

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationCompat

class NexoraGuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentForegroundPkg: String = ""

    private val ticker = object : Runnable {
        override fun run() {
            if (currentForegroundPkg.isNotEmpty()) {
                enforcePackage(currentForegroundPkg)
            }
            val pm = getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
            val km = getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            val unlocked = (pm?.isInteractive == true) && (km?.isKeyguardLocked != true)
            NexoraRulesEngine.onForegroundHeartbeat(this@NexoraGuardService, currentForegroundPkg, unlocked)
            checkAllowanceCountdown()
            NexoraVoiceAnnouncer.tickSchedule(this@NexoraGuardService)
            if (currentForegroundPkg.isNotBlank() && NexoraRulesEngine.isControlledEntertainmentApp(this@NexoraGuardService, currentForegroundPkg)) NexoraVoiceAnnouncer.checkAllowanceVoiceWarning(this@NexoraGuardService, NexoraRulesEngine.getRemainingAllowanceSeconds(this@NexoraGuardService))
            handler.postDelayed(this, 3000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        createNotificationChannel()
        NexoraVoiceAnnouncer.init(this)
        handler.post(ticker)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg.isBlank()) return
        currentForegroundPkg = pkg
        enforcePackage(pkg)
    }

    private fun enforcePackage(pkg: String) {
        val decision = NexoraRulesEngine.evaluateApp(this, pkg)
        if (decision.blocked) {
            NexoraVoiceAnnouncer.onBlockTriggered(this, decision.reasonTitle)
            val intent = Intent(this, BlockScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("blocked_pkg", pkg)
                putExtra("reason_title", decision.reasonTitle)
                putExtra("reason_detail", decision.reasonDetail)
            }
            startActivity(intent)
        }
    }

    private fun checkAllowanceCountdown() {
        if (!NexoraRulesEngine.isControlledEntertainmentApp(this@NexoraGuardService, currentForegroundPkg)) return
        if (NexoraRulesEngine.isOvernightStrictLock()) return
        val remaining = NexoraRulesEngine.getRemainingAllowanceSeconds(this)
        val alertSec = NexoraRulesEngine.shouldFireCountdownAlert(this, remaining) ?: return
        val label = when (alertSec) {
            600 -> "10 minutes remaining in your daily entertainment allowance."
            300 -> "5 minutes remaining in your daily entertainment allowance."
            60 -> "1 minute remaining before entertainment apps lock."
            20 -> "20 seconds remaining before lock!"
            else -> "Daily 60-minute allowance reached 0. Entertainment apps locked."
        }
        sendNotification("Nexora Screen-Time Alert", label)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "nexora_alerts",
                "Nexora Enforcement Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun sendNotification(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, "nexora_alerts")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 10000).toInt(), notif)
    }

    override fun onInterrupt() {
        NexoraSyncManager.syncNow(this, "Accessibility Guard Interrupted", null)
        handler.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        NexoraSyncManager.syncNow(this, "Accessibility Guard Stopped/Disabled", null)
        NexoraVoiceAnnouncer.shutdown()
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }
}
