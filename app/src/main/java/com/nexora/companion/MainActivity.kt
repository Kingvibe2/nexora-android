package com.nexora.companion

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val textView = TextView(this).apply {
            text = "Nexora Companion v1.0\nReady for Phase 1!"
            textSize = 22f
            setPadding(48, 96, 48, 48)
        }
        setContentView(textView)
    }
}
