package com.example.commenttracker

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

object ModeManager {
    enum class Mode(val label: String) { POSTS("📝 Posts"), LIVE("🔴 Live") }

    var mode = Mode.POSTS
        private set

    /** The service sets this to stop Turbo and refresh the overlay on mode change. */
    var onModeChanged: (() -> Unit)? = null

    fun switchTo(m: Mode) {
        if (m == mode) return
        mode = m
        CommentStore.reset()          // switching modes wipes the count, by design
        onModeChanged?.invoke()
    }

    fun label() = mode.label

    /** Two-button bar for the overlay panel. */
    fun buildBar(ctx: Context, onChange: () -> Unit): View {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val buttons = mutableListOf<Button>()
        fun paint() = buttons.forEachIndexed { i, b ->
            b.alpha = if (Mode.values()[i] == mode) 1f else 0.45f
        }
        Mode.values().forEach { m ->
            Button(ctx).apply {
                text = m.label
                textSize = 11f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setOnClickListener { switchTo(m); paint(); onChange() }
                buttons.add(this)
                row.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        paint()
        return row
    }
}
