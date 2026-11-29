package com.example.commenttracker

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48)
        }
        status = TextView(this).apply { textSize = 16f; setPadding(0, 0, 0, 32) }
        root.addView(status)

        fun btn(label: String, action: () -> Unit) =
            root.addView(Button(this).apply {
                text = label; isAllCaps = false
                setOnClickListener { action(); refresh() }
            })

        btn("⚙️ Enable Accessibility") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        btn("♻️ Reset Count") { CommentStore.reset() }
        btn("📋 Copy Results") {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("comments", CommentStore.export()))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
        btn("🐞 Toggle Debug Dump (Logcat)") {
            CommentParser.DEBUG_DUMP = !CommentParser.DEBUG_DUMP
        }

        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val on = CommentTrackerService.instance != null
        status.text = buildString {
            appendLine(if (on) "✅ Service running" else "❌ Service off, enable it in Accessibility")
            appendLine("Mode: ${ModeManager.label()}")
            appendLine("Debug dump: ${if (CommentParser.DEBUG_DUMP) "ON" else "off"}")
            appendLine()
            append(CommentStore.export())
        }
    }
}
