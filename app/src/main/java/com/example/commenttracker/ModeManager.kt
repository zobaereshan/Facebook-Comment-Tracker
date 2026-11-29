package com.example.commenttracker

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

object ModeManager {
    enum class Mode(val label: String) { POSTS("📝 Posts"), LIVE("🔴 Live") }

    var mode = Mode.POSTS; private set
    private val buttons = mutableMapOf<Mode, TextView>()
    var onModeChanged: () -> Unit = {}

    fun label() = mode.label

    fun set(m: Mode) {
        if (m == mode) return
        mode = m
        CommentStore.reset()          // switching wipes the count
        paint(); onModeChanged()
    }

    fun buildBar(ctx: Context, onChange: () -> Unit): View {
        buttons.clear()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            Mode.values().forEach { m ->
                val b = TextView(ctx).apply {
                    text = m.label; textSize = 12f
                    setTextColor(0xFFFFFFFF.toInt())
                    setPadding(20, 10, 20, 10)
                    setOnClickListener { set(m); onChange() }
                }
                buttons[m] = b; addView(b)
            }
            addView(TextView(ctx).apply {
                text = "♻️ Reset"; textSize = 12f
                setTextColor(0xFFFFFFFF.toInt())
                setBackgroundColor(0xFF6D4C41.toInt())
                setPadding(20, 10, 20, 10)
                setOnClickListener { CommentStore.reset(); onChange() }
            })
            paint()
        }
    }

    private fun paint() = buttons.forEach { (m, b) ->
        b.setBackgroundColor(if (m == mode) 0xFF43A047.toInt() else 0xFF424242.toInt())
    }
}
