package com.example.commenttracker

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

object ModeManager {
    var mode = TrackMode.POST
        private set

    fun switchTo(m: TrackMode) {
        mode = m
        SmartCounter.reset()
        if (m == TrackMode.POST) CommentStore.reset("Post")
        else CommentStore.startLiveSession(
            (if (m == TrackMode.LIVE) "Live " else "Replay ") + java.util.Date()
        )
    }

    fun label() = when (mode) {
        TrackMode.POST -> "💬 POST"
        TrackMode.LIVE -> "🔴 LIVE"
        TrackMode.REPLAY -> "⏪ WAS LIVE"
    }

    /** Drop this row into your overlay layout. */
    fun buildBar(ctx: Context, onChange: () -> Unit): View {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val buttons = mutableListOf<Button>()
        fun paint() = buttons.forEachIndexed { i, b ->
            b.alpha = if (TrackMode.values()[i] == mode) 1f else 0.45f
        }
        listOf("💬 Post", "🔴 Live", "⏪ Was Live").forEachIndexed { i, txt ->
            Button(ctx).apply {
                text = txt
                textSize = 11f
                setTextColor(Color.WHITE)
                setOnClickListener { switchTo(TrackMode.values()[i]); paint(); onChange() }
                buttons.add(this)
                row.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        paint()
        return row
    }
}