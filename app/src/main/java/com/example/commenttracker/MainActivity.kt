package com.example.commenttracker

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        status = TextView(this).apply { textSize = 16f }
        root.addView(status)

        fun btn(label: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { action(); refresh() }
            })
        }

        btn("⚙️ Enable Accessibility") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        btn("🔄 Reset Post Count") { CommentStore.reset() }
        btn("🔴 Start Live") {
            CommentStore.startLiveSession("live")
            CommentTrackerService.instance?.onLiveSessionStarted()
        }
        btn("⏹ End Live") { CommentStore.endLiveSession() }
        btn("📤 Export") { LiveExporter.export(this) }
        btn("🏆 Export Regulars") { LiveExporter.exportRegulars(this) }

        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val svc = if (CommentTrackerService.instance != null) "✅ Service running" else "❌ Service off"
        val mode = if (CommentStore.liveMode) "🔴 Live session active" else "💬 Post mode"
        val past = SessionArchive.loadAll(this).size
        status.text = "$svc\n$mode\n${CommentStore.total()} comments counted\n$past lives archived"
    }
}