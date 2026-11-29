package com.example.commenttracker

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.*
import android.widget.LinearLayout
import android.widget.TextView

class OverlayManager(private val ctx: Context, private val onTurbo: () -> Unit = {}) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var panel: LinearLayout? = null
    private var body: TextView? = null
    private var turboBtn: TextView? = null
    private var status: TextView? = null

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = 20; y = 200 }

    fun show() {
        if (panel != null) return

        val handle = TextView(ctx).apply {
            text = "⠿ Comment Tracker (drag here)"
            setTextColor(Color.LTGRAY); textSize = 11f
            setPadding(8, 8, 8, 12)
        }

        turboBtn = TextView(ctx).apply {
            text = "🤖 Turbo"
            setTextColor(Color.WHITE); textSize = 13f
            setBackgroundColor(0xFF1E88E5.toInt())
            setPadding(24, 12, 24, 12)
            setOnClickListener { onTurbo() }
        }

        status = TextView(ctx).apply {
            setTextColor(0xFFFFD54F.toInt()); textSize = 11f
            setPadding(8, 6, 8, 0)
            visibility = View.GONE
        }

        body = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = 12f
            setPadding(8, 12, 8, 8)
            text = "Tracking…"
        }

        panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xCC000000.toInt())
            setPadding(16, 12, 16, 12)
            addView(handle)
            addView(ModeManager.buildBar(ctx) { refresh() })
            addView(turboBtn)
            addView(status)
            addView(body)
        }

        var dx = 0f; var dy = 0f
        handle.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = lp.x - e.rawX; dy = lp.y - e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    val dm = ctx.resources.displayMetrics
                    val p = panel ?: return@setOnTouchListener true
                    lp.x = (e.rawX + dx).toInt().coerceIn(0, maxOf(0, dm.widthPixels - p.width))
                    lp.y = (e.rawY + dy).toInt().coerceIn(0, maxOf(0, dm.heightPixels - p.height))
                    wm.updateViewLayout(p, lp)
                }
                MotionEvent.ACTION_UP -> v.performClick()
            }
            true
        }

        wm.addView(panel, lp)
        refresh()
    }

    fun setTurbo(running: Boolean, msg: String) {
        turboBtn?.post {
            turboBtn?.text = if (running) "⏹️ Stop Turbo" else "🤖 Turbo"
            turboBtn?.setBackgroundColor(if (running) 0xFFE53935.toInt() else 0xFF1E88E5.toInt())
            status?.text = msg
            status?.visibility = View.VISIBLE
        }
    }

fun refresh() = update(
    "${ModeManager.label()} · ${CommentStore.total()} comments",
    CommentStore.ranking().take(10),
    CommentStore.spamRanking().take(5)
)

fun update(
    header: String,
    rows: List<Pair<String, Int>>,
    spam: List<Triple<String, String, Int>> = emptyList()
) {
    body?.post {
        turboBtn?.visibility =
            if (ModeManager.mode == ModeManager.Mode.LIVE) View.GONE else View.VISIBLE
        body?.text = buildString {
            appendLine(header)
            if (rows.isEmpty()) appendLine("No comments yet, scroll the comments.")
            rows.forEachIndexed { i, (a, c) -> appendLine("${i + 1}. $a — $c") }
            if (spam.isNotEmpty()) {
                appendLine()
                appendLine("🚫 SPAM")
                spam.forEachIndexed { i, (n, w, t) -> appendLine("${i + 1}. $n — \"$w\" ×$t") }
            }
        }.trimEnd()
    }
}

    fun hide() {
        panel?.let { wm.removeView(it) }
        panel = null; body = null; turboBtn = null; status = null
    }
}
