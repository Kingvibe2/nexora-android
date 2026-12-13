package com.nexora.companion

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class BlockScreenActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goHome() }
        })

        val title = intent.getStringExtra("reason_title") ?: "APP RESTRICTED"
        val detail = intent.getStringExtra("reason_detail") ?: "Blocked by Nexora policy."
        val lcNow = NexoraRulesEngine.formatEthiopianTime()
        val remMin = NexoraRulesEngine.getRemainingAllowanceSeconds(this) / 60

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(15, 18, 28))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(40), dp(24), dp(32))
        }

        fun addLabel(txt: String, size: Float, color: Int, bold: Boolean = false) {
            root.addView(TextView(this).apply {
                text = txt; textSize = size; setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
        }

        addLabel("NEXORA ENFORCEMENT", 13f, Color.rgb(91, 145, 255), true)
        addLabel(title, 22f, Color.WHITE, true)
        addLabel("\n$detail\n", 15f, Color.rgb(190, 200, 215))
        addLabel("Ethiopian Time: $lcNow  |  Remaining Allowance: ${remMin}m", 13f, Color.rgb(140, 210, 170), true)

        root.addView(Button(this).apply {
            text = "Return to Home Screen"
            setOnClickListener { goHome() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })

        root.addView(Button(this).apply {
            text = "Emergency / Phone Calls"
            setOnClickListener { startActivity(Intent(Intent.ACTION_DIAL)) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        val overrideBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply { setColor(Color.rgb(29, 35, 49)); cornerRadius = dp(14).toFloat() }
        }

        val mistakes = NexoraSyncManager.getTwoMistakes(this)
        val usedToday = NexoraRulesEngine.getOverridesTodayCount(this)

        overrideBox.addView(TextView(this).apply {
            text = "5-MINUTE EMERGENCY OVERRIDE ($usedToday/3 USED TODAY)"
            textSize = 12f; setTextColor(Color.rgb(255, 180, 90)); typeface = Typeface.DEFAULT_BOLD
        })

        if (mistakes.size >= 2) {
            val (q1, q2) = mistakes[0] to mistakes[1]
            val ans1 = EditText(this).apply { hint = "Recall answer for Q1 (min 20 chars)..."; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
            val ans2 = EditText(this).apply { hint = "Recall answer for Q2 (min 20 chars)..."; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
            overrideBox.addView(TextView(this).apply { text = "\nQ1 [${q1.topic}]: ${q1.question}"; textSize = 13f; setTextColor(Color.rgb(215, 225, 240)) })
            overrideBox.addView(ans1)
            overrideBox.addView(TextView(this).apply { text = "\nQ2 [${q2.topic}]: ${q2.question}"; textSize = 13f; setTextColor(Color.rgb(215, 225, 240)) })
            overrideBox.addView(ans2)
            overrideBox.addView(Button(this).apply {
                text = "Submit 2 Recall Answers & Unlock 5m"
                setOnClickListener {
                    if (!isValidRecall(ans1.text.toString().trim(), q1) || !isValidRecall(ans2.text.toString().trim(), q2)) {
                        Toast.makeText(this@BlockScreenActivity, "Write complete, relevant answers for both Q1 and Q2.", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (!NexoraRulesEngine.activateEmergencyOverride(this@BlockScreenActivity)) {
                        NexoraVoiceAnnouncer.speak(this@BlockScreenActivity, "Emergency override denied. Maximum 3 overrides per day reached.", urgent = true, repeatTwice = false)
                        return@setOnClickListener
                    }
                    NexoraSyncManager.markMistakesSolved(this@BlockScreenActivity, listOf(q1.id, q2.id))
                    Toast.makeText(this@BlockScreenActivity, "2 mistakes cleared! 5-minute override active.", Toast.LENGTH_LONG).show()
                    finish()
                }
            })
        } else {
            val input = EditText(this).apply { hint = "Type phrase here..."; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
            overrideBox.addView(TextView(this).apply { text = "Type I NEED 5 MINUTES FOR AN EMERGENCY below to unlock for 5 minutes:"; textSize = 12f; setTextColor(Color.rgb(180, 190, 207)) })
            overrideBox.addView(input)
            overrideBox.addView(Button(this).apply {
                text = "Activate 5-Minute Override"
                setOnClickListener {
                    if (input.text.toString().trim().uppercase() == "I NEED 5 MINUTES FOR AN EMERGENCY") {
                        if (!NexoraRulesEngine.activateEmergencyOverride(this@BlockScreenActivity)) {
                            NexoraVoiceAnnouncer.speak(this@BlockScreenActivity, "Emergency override denied. Maximum 3 overrides per day reached.", urgent = true, repeatTwice = false)
                            return@setOnClickListener
                        }
                        Toast.makeText(this@BlockScreenActivity, "5-minute override active.", Toast.LENGTH_LONG).show()
                        finish()
                    } else Toast.makeText(this@BlockScreenActivity, "Exact phrase required.", Toast.LENGTH_SHORT).show()
                }
            })
        }

        root.addView(overrideBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun isValidRecall(answer: String, item: NexoraSyncManager.MistakeItem): Boolean {
        if (answer.length < 20) return false
        val words = answer.lowercase().split(Regex("\\W+")).filter { it.length >= 3 }.toSet()
        if (words.size < 4) return false
        val keys = (item.topic + " " + item.question).lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
        return keys.isEmpty() || words.any { it in keys }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); flags = Intent.FLAG_ACTIVITY_NEW_TASK })
        finish()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
