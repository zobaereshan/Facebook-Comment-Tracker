package com.example.commenttracker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

class TurboScroller(
    private val svc: AccessibilityService,
    private val scan: () -> Boolean,
    private val onState: (running: Boolean, status: String) -> Unit
) {
    private val h = Handler(Looper.getMainLooper())
    var running = false
        private set
    private var pages = 0
    private var idle = 0
    private var stuck = 0

    // Only loads hidden comments/replies. Plain "See more" is skipped on purpose:
    // expanding long text changes it, which could double count that comment.
    private val expander = Regex(
        """^(view|see|load) (all |\d+ )?(more |previous |earlier |older )?(comments?|repl(y|ies))""" +
                """|^\d+ repl(y|ies)$""",
        RegexOption.IGNORE_CASE
    )

    fun toggle() = if (running) stop("⏹️ Turbo stopped") else start()

    private fun start() {
        running = true; pages = 0; idle = 0; stuck = 0
        onState(true, "🤖 Turbo starting…")
        h.post(step)
    }

    fun stop(msg: String) {
        running = false
        h.removeCallbacks(step)
        onState(false, msg)
    }

    private val step = object : Runnable {
        override fun run() {
            if (!running) return
            val root = svc.rootInActiveWindow
            if (root == null || root.packageName != "com.facebook.katana") {
                stop("⏹️ Turbo stopped, left Facebook"); return
            }

            val gotNew = scan()
            val clicked = clickExpanders(root)

            idle = if (gotNew || clicked) 0 else idle + 1
            if (idle >= 6) { stop("✅ Reached the end · $pages pages"); return }

            val moved = clicked || scrollForward(root)
            stuck = if (moved) 0 else stuck + 1
            if (stuck >= 3) { stop("✅ Can't scroll further · $pages pages"); return }

            pages++
            onState(true, "🤖 Turbo · page $pages")
            // Wait longer after tapping "View more" so the new comments can load
            h.postDelayed(this, if (clicked) 700L else 300L)
        }
    }

    private fun clickExpanders(root: AccessibilityNodeInfo): Boolean {
        var clicks = 0
        walk(root) { n ->
            if (clicks >= 3) return@walk
            val s = (n.text ?: n.contentDescription)?.toString()?.trim() ?: return@walk
            if (s.length < 60 && expander.containsMatchIn(s)) {
                var c: AccessibilityNodeInfo? = n
                while (c != null && !c.isClickable) c = c.parent
                if (c?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) clicks++
            }
        }
        return clicks > 0
    }

    private fun scrollForward(root: AccessibilityNodeInfo): Boolean {
        val list = biggestScrollable(root)
        if (list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true) return true
        return swipeUp()
    }

    /** Fallback: a slow finger swipe, no fling, if Facebook ignores the scroll action. */
    private fun swipeUp(): Boolean {
        val dm = svc.resources.displayMetrics
        val x = dm.widthPixels / 2f
        val path = Path().apply {
            moveTo(x, dm.heightPixels * 0.75f)
            lineTo(x, dm.heightPixels * 0.30f)
        }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        return svc.dispatchGesture(g, null, null)
    }

    private fun biggestScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        val r = Rect()
        walk(root) { n ->
            if (n.isScrollable) {
                n.getBoundsInScreen(r)
                val a = r.width() * r.height()
                if (a > bestArea) { best = n; bestArea = a }
            }
        }
        return best
    }

    private fun walk(n: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null) return
        f(n)
        for (i in 0 until n.childCount) walk(n.getChild(i), f)
    }
}