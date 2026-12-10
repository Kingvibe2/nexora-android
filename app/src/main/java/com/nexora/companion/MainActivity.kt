package com.nexora.companion

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private val backgroundColor = Color.rgb(15, 18, 28)
    private val cardColor = Color.rgb(29, 35, 49)
    private val accentColor = Color.rgb(91, 145, 255)
    private val mainText = Color.WHITE
    private val secondaryText = Color.rgb(180, 190, 207)
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(backgroundColor); isFillViewport = true }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(28), dp(20), dp(28)) }
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        renderDashboard()
    }

    private fun renderDashboard() {
        root.removeAllViews()
        val lcNow = NexoraRulesEngine.formatEthiopianTime()
        val remSec = NexoraRulesEngine.getRemainingAllowanceSeconds(this)
        val remMin = remSec / 60
        val remSecPart = remSec % 60
        val usedMin = (NexoraRulesEngine.DAILY_ALLOWANCE_SECONDS - remSec) / 60

        val usageGranted = hasUsageStatsPermission()
        val accessGranted = isAccessibilityEnabled()
        val overlayGranted = Settings.canDrawOverlays(this)
        val batteryIgnored = isIgnoringBatteryOptimizations()

        val activeLecture = NexoraRulesEngine.getActiveLectureName()
        val activeStudy = NexoraRulesEngine.getActiveStudyBlockName()
        val overnightLock = NexoraRulesEngine.isOvernightStrictLock()
        val overrideActive = NexoraRulesEngine.isEmergencyOverrideActive(this)

        addText(root, "NEXORA", 30f, accentColor, true)
        addText(root, "COMPANION 2.0   •  $lcNow", 13f, secondaryText, true)
        addSpace(root, 18)
        addText(root, "Your digital discipline dashboard", 21f, mainText, true)
        addText(root, "Local-first enforcement for Bahir Dar University schedule.", 14f, secondaryText)
        addSpace(root, 18)

        val allowanceVal = if (usageGranted) "${remMin}m ${remSecPart}s remaining (${usedMin}m used)" else "Usage Access permission required"
        addSection(root, "DAILY ENTERTAINMENT ALLOWANCE (60 MIN SHARED)", allowanceVal, "Shared across TikTok, Facebook, Instagram, Telegram, YouTube & Games. Resets at 12:00 AM L (6:00 AM EAT).")

        val modeValue = when {
            overrideActive -> "5-Minute Emergency Override Active (${NexoraRulesEngine.getOverrideRemainingSeconds(this)}s left)"
            overnightLock -> "OVERNIGHT LOCK ACTIVE (4:00 PM – 11:45 AM LC)"
            activeLecture != null -> "LECTURE ACTIVE: $activeLecture"
            activeStudy != null -> "STUDY BLOCK ACTIVE: $activeStudy"
            else -> "Daytime Window Active (11:45 AM – 4:00 PM LC)"
        }
        addSection(root, "CURRENT ENFORCEMENT STATE", modeValue, "Overnight (4:00 PM – 11:45 AM L): Only Gmail, Outlook & Calls allowed. Lectures/Study: Entertainment & media blocked.")
        addPermissionsCard(usageGranted, accessGranted, overlayGranted, batteryIgnored)
        addSection(root, "EMERGENCY OVERRIDE LOG", "Overrides used today: ${NexoraRulesEngine.getOverridesTodayCount(this)}", "5-minute override unlocks blocked apps temporarily without changing your timetable. Emergency calls always work.")
        addCloudSyncCard(root)
    }

    private fun addPermissionsCard(usageGranted: Boolean, accessGranted: Boolean, overlayGranted: Boolean, batteryIgnored: Boolean) {
        val permCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply { setColor(cardColor); cornerRadius = dp(16).toFloat() }
        }
        root.addView(permCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        addText(permCard, "REQUIRED ANDROID PERMISSIONS", 12f, accentColor, true)
        addSpace(permCard, 8)
        addText(permCard, "Usage Access: ${if (usageGranted) "ON" else "OFF"}  |  Guard Service: ${if (accessGranted) "ON" else "OFF"}\nOverlay: ${if (overlayGranted) "ON" else "OFF"}  |  Battery Unrestricted: ${if (batteryIgnored) "ON" else "OFF"}", 13f, mainText, true)
        addSpace(permCard, 10)
        if (!usageGranted) addActionButton(permCard, "1. Grant Usage Access") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
}
        if (!accessGranted) addActionButton(permCard, "2. Enable Nexora Accessibility Guard") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        if (!overlayGranted) addActionButton(permCard, "3. Allow Display Over Other Apps") { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        if (!batteryIgnored) addActionButton(permCard, "4. Disable Samsung Battery Optimization") { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        if (usageGranted && accessGranted && overlayGranted && batteryIgnored) addText(permCard, "All 4 enforcement permissions are active.", 13f, Color.rgb(120, 220, 150), true)
    }

    private fun addActionButton(parent: LinearLayout, label: String, onClick: () -> Unit) {
        val btn = Button(this).apply { text = label; setOnClickListener { onClick() } }
        parent.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    private fun hasUsageStatsPermission(): Boolean = (getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED

    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${NexoraGuardService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) if (splitter.next().equals(expected, ignoreCase = true)) return true
        return false
    }

    private fun isIgnoringBatteryOptimizations(): Boolean = (getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun addSection(parent: LinearLayout, heading: String, value: String, description: String) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)); background = GradientDrawable().apply { setColor(cardColor); cornerRadius = dp(16).toFloat() } }
        parent.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        addText(card, heading, 12f, accentColor, true); addSpace(card, 8); addText(card, value, 17f, mainText, true); addSpace(card, 6); addText(card, description, 13f, secondaryText)
    }

    private fun addText(parent: LinearLayout, value: String, size: Float, color: Int, bold: Boolean = false) {
        val text = TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.START }
        parent.addView(text, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun addSpace(parent: LinearLayout, height: Int) { parent.addView(TextView(this), LinearLayout.LayoutParams(1, dp(height))) }


    private fun addCloudSyncCard(parent: LinearLayout) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply { setColor(cardColor); cornerRadius = dp(16).toFloat() }
        }
        parent.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        addText(card, "CLOUD & TELEGRAM SYNC (PHASE 3)", 12f, accentColor, true)
        addSpace(card, 8)
        val urlText = NexoraSyncManager.getUrl(this).ifBlank { "No Render URL set (Offline mode)" }
        addText(card, NexoraSyncManager.getLastSync(this), 16f, mainText, true)
        addSpace(card, 4)
        addText(card, urlText, 12f, secondaryText)
        addSpace(card, 10)
        val btnCfg = Button(this).apply {
            text = "CONFIGURE RENDER & TELEGRAM SYNC"
            setTextColor(0xFF0B1220.toInt())
            background = GradientDrawable().apply { setColor(accentColor); cornerRadius = dp(10).toFloat() }
            setOnClickListener { showSyncDialog() }
        }
        card.addView(btnCfg)
        addSpace(card, 8)
        val btnNow = Button(this).apply {
            text = "SYNC NOW WITH RENDER"
            setTextColor(mainText)
            background = GradientDrawable().apply { setColor(0xFF1F2937.toInt()); cornerRadius = dp(10).toFloat() }
            setOnClickListener {
                NexoraSyncManager.syncNow(this@MainActivity, null) { status ->
                    runOnUiThread {
                        android.widget.Toast.makeText(this@MainActivity, status, android.widget.Toast.LENGTH_SHORT).show()
                        renderDashboard()
                    }
                }
            }
        }
        card.addView(btnNow)
        addSpace(card, 8)
        val btnVoice = Button(this).apply {
            text = "TEST VOICE & CHIME ALERT"
            setTextColor(mainText)
            background = GradientDrawable().apply { setColor(0xFF1F2937.toInt()); cornerRadius = dp(10).toFloat() }
            setOnClickListener {
                NexoraVoiceAnnouncer.speak(this@MainActivity, "Nexora voice alert is working clearly.", urgent = true, repeatTwice = true)
            }
        }
        card.addView(btnVoice)
        addSpace(card, 8)
        val btnNotifVoice = Button(this).apply {
            text = "ENABLE TELEGRAM VOICE READER"
            setTextColor(mainText)
            background = GradientDrawable().apply { setColor(0xFF1F2937.toInt()); cornerRadius = dp(10).toFloat() }
            setOnClickListener {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            }
        }
        card.addView(btnNotifVoice)
    }

    private fun showSyncDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(4)) }
        val urlInput = android.widget.EditText(this).apply {
            hint = "https://onrender.com"
            setText(NexoraSyncManager.getUrl(this@MainActivity).ifBlank { "https://nexora-bot-luvk.onrender.com" })
        }
        val secInput = android.widget.EditText(this).apply {
            hint = "COMPANION_SECRET (default: nexora-bdu-2026)"
            setText(NexoraSyncManager.getSecret(this@MainActivity))
        }
        box.addView(urlInput)
        box.addView(secInput)
        android.app.AlertDialog.Builder(this)
            .setTitle("Render & Telegram Sync")
            .setView(box)
            .setPositiveButton("Save & Sync") { _, _ ->
                NexoraSyncManager.saveConfig(this, urlInput.text.toString(), secInput.text.toString())
                NexoraSyncManager.syncNow(this, null) { status ->
                    runOnUiThread {
                        android.widget.Toast.makeText(this, status, android.widget.Toast.LENGTH_SHORT).show()
                        renderDashboard()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
