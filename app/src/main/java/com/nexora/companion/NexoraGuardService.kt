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
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        createNotificationChannel()
        NexoraVoiceAnnouncer.init(this)
        handler.post(ticker)
    }

    
    private val BROWSER_PKGS = setOf(
        "com.opera.browser", "com.opera.mini.native", "com.opera.gx", "com.opera.touch",
        "com.android.chrome", "org.mozilla.firefox", "com.brave.browser",
        "com.microsoft.emmx", "com.duckduckgo.mobile.android", "com.UCMobile.intl",
        "com.mi.globalbrowser", "com.sec.android.app.sbrowser"
    )
    private val ENT_DOMAINS = listOf(
        "youtube.com", "youtu.be",
        "facebook.com", "fb.watch", "fb.com",
        "tiktok.com", "instagram.com", "threads.net",
        "twitter.com", "x.com",
        "reddit.com", "pinterest.com",
        "netflix.com", "twitch.tv",
        "snapchat.com", "likee.video", "kwai.com"
    )
    private fun isUrlBarNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        val cls = (node.className?.toString() ?: "").lowercase()
        val viewId = (node.viewIdResourceName ?: "").lowercase()
        if (cls.contains("edittext")) return true
        if (viewId.contains("url") || viewId.contains("address") || viewId.contains("omnibox") || viewId.contains("location")) return true
        return false
    }
    private fun containsEntSite(node: android.view.accessibility.AccessibilityNodeInfo?, depth: Int = 0): Boolean {
        if (node == null || depth > 8) return false
        if (isUrlBarNode(node)) {
            val txt = (node.text?.toString() ?: "").lowercase().trim()
            if (txt.isNotEmpty() && !txt.contains(" ") && ENT_DOMAINS.any { txt.contains(it) }) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = try { node.getChild(i) } catch (_: Exception) { null }
            if (child != null) {
                val hit = containsEntSite(child, depth + 1)
                try { child.recycle() } catch (_: Exception) {}
                if (hit) return true
            }
        }
        return false
    }

    private fun resolveEffectivePackage(rawPkg: String): String {
        val lower = rawPkg.lowercase()
        if (BROWSER_PKGS.contains(lower) || lower.contains("opera") || lower.contains("browser")) {
            val root = try { rootInActiveWindow } catch (_: Exception) { null }
            if (root != null) {
                val isEnt = containsEntSite(root, 0)
                try { root.recycle() } catch (_: Exception) {}
                if (isEnt) return "web.entertainment.browser"
            }
        }
        return rawPkg
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val rawPkg = event?.packageName?.toString() ?: return
        if (rawPkg.isBlank()) return
        val pkg = resolveEffectivePackage(rawPkg)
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
        NexoraVoiceAnnouncer.speak(this@NexoraGuardService, label, urgent = true, repeatTwice = (alertSec == 300 || alertSec == 0))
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
