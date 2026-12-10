package com.nexora.companion

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class BlockScreenActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        val title = intent.getStringExtra("reason_title") ?: "APP RESTRICTED"
        val detail = intent.getStringExtra("reason_detail") ?: "Blocked by Nexora policy."
        val lcNow = NexoraRulesEngine.formatEthiopianTime()
        val remSec = NexoraRulesEngine.getRemainingAllowanceSeconds(this)
        val remMin = remSec / 60

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.rgb(15, 18, 28))
            setPadding(dp(24), dp(48), dp(24), dp(24))
        }

        fun addLabel(txt: String, size: Float, color: Int, bold: Boolean = false) {
            val tv = TextView(this).apply {
                text = txt
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            root.addView(tv)
        }

        addLabel("NEXORA ENFORCEMENT", 13f, Color.rgb(91, 145, 255), true)
        addLabel(title, 22f, Color.WHITE, true)
        addLabel("\n$detail\n", 15f, Color.rgb(190, 200, 215))
        addLabel("Ethiopian Time: $lcNow  |  Remaining Allowance: ${remMin}m", 13f, Color.rgb(140, 210, 170), true)

        val homeBtn = Button(this).apply {
            text = "Return to Home Screen"
            setOnClickListener { goHome() }
        }
        root.addView(homeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(24)
        })

        val dialBtn = Button(this).apply {
            text = "Emergency / Phone Calls"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_DIAL))
            }
        }
        root.addView(dialBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })

        val overrideBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.rgb(29, 35, 49))
                cornerRadius = dp(14).toFloat()
            }
        }
        val boxTitle = TextView(this).apply {
            text = "5-MINUTE EMERGENCY OVERRIDE"
            textSize = 12f
            setTextColor(Color.rgb(255, 180, 90))
            typeface = Typeface.DEFAULT_BOLD
        }
        val boxHint = TextView(this).apply {
            text = "Type I NEED 5 MINUTES FOR AN EMERGENCY below to unlock for 5 minutes (logged):"
            textSize = 12f
            setTextColor(Color.rgb(180, 190, 207))
        }
        val input = EditText(this).apply {
            hint = "Type phrase here..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        val overrideBtn = Button(this).apply {
            text = "Activate 5-Minute Override"
            setOnClickListener {
                val entered = input.text.toString().trim().uppercase()
                if (entered == "I NEED 5 MINUTES FOR AN EMERGENCY") {
                    if (!NexoraRulesEngine.activateEmergencyOverride(this@BlockScreenActivity)) {
                    NexoraVoiceAnnouncer.speak(this@BlockScreenActivity, "Emergency override denied. Maximum 3 overrides per day reached.", urgent = true, repeatTwice = false)
                    return@setOnClickListener
                }
                    Toast.makeText(this@BlockScreenActivity, "5-minute override active.", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    Toast.makeText(this@BlockScreenActivity, "Exact phrase required.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        overrideBox.addView(boxTitle)
        overrideBox.addView(boxHint)
        overrideBox.addView(input)
        overrideBox.addView(overrideBtn)

        root.addView(overrideBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(28)
        })

        setContentView(root)
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
