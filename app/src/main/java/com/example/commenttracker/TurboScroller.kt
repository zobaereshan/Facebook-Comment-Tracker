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
    private val onState: (running: Boolean, msg: String) -> Unit
) {
    var running = false; private set

    private val h = Handler(Looper.getMainLooper())
    private val fb = setOf("com.facebook.katana", "com.facebook.lite")

    // Tuning
    private val MAX_NO_NEW = 40        // pages in a row with zero new comments
    private val MAX_STUCK = 8          // rounds in a row where the screen didn't change
    private val MAX_ROUNDS = 6000      // hard safety limit
    private val BASE_DELAY = 450L      // normal wait between scrolls
    private val TAP_DELAY = 1300L      // wait after tapping "View more"
    private val LOAD_DELAY = 1500L     // wait while spinner is visible

    private var pages = 0
    private var rounds = 0
    private var noNew = 0
    private var stuck = 0
    private var lastSig: String? = null
    private val tappedKeys = HashSet<String>()

    private val expandRx = Regex(
        """^(view|see|load|show)\b.*\b(comments?|repl(y|ies)|more)\b|^\d+\s+repl(y|ies)$""",
        RegexOption.IGNORE_CASE
    )

    fun toggle() { if (running) stop("⏹️ Turbo stopped") else start() }

    fun start() {
        running = true
        pages = 0; rounds = 0; noNew = 0; stuck = 0
        lastSig = null; tappedKeys.clear()
        onState(true, "🤖 Turbo starting…")
        h.post(step)
    }

    fun stop(msg: String) {
        running = false
        h.removeCallbacks(step)
        onState(false, msg)
    }

    private fun finish(reason: String) {
        scan()
        stop("✅ $reason · $pages pages · ${CommentStore.total()} comments")
    }

    private val step = object : Runnable {
        override fun run() {
            if (!running) return
            val root = svc.rootInActiveWindow
            if (root == null || root.packageName?.toString() !in fb) {
                stop("⏸️ Turbo paused: open the Facebook comments first"); return
            }
            rounds++

            // 1. Did the screen actually change since last round?
            val sig = signature(root)
            val moved = lastSig == null || sig != lastSig
            lastSig = sig
            if (moved) { stuck = 0; pages++; tappedKeys.clear() } else stuck++

            // 2. Count what's visible
            val gotNew = scan()
            noNew = if (gotNew) 0 else noNew + 1

            // 3. Facebook still loading? Just wait, don't count it as a failure.
            if (hasSpinner(root)) {
                stuck = 0
                status("⏳ loading")
                h.postDelayed(this, LOAD_DELAY); return
            }

            // 4. Open hidden comments / replies
            if (tapExpanders(root) > 0) {
                stuck = 0; noNew = 0
                status("📂 opening more")
                h.postDelayed(this, TAP_DELAY); return
            }

            // 5. Stop rules
            when {
                stuck >= MAX_STUCK -> { finish("Reached the end"); return }
                noNew >= MAX_NO_NEW -> { finish("No new comments for $MAX_NO_NEW pages"); return }
                rounds >= MAX_ROUNDS -> { finish("Safety limit"); return }
            }

            // 6. Scroll, escalating when stuck
            val delay = when (stuck) {
                0 -> { scrollDown(root); BASE_DELAY }
                1 -> { scrollDown(root); 1200L }
                2 -> { swipeUp(); 1500L }
                3 -> { jiggle(root); 1800L }
                4 -> { swipeUp(); 2500L }
                else -> { if (stuck % 2 == 0) jiggle(root) else swipeUp(); 3000L }
            }
            status(if (stuck > 0) "🔄 retry $stuck/$MAX_STUCK" else "🤖")
            h.postDelayed(this, delay)
        }
    }

    private fun status(prefix: String) =
        onState(true, "$prefix · page $pages · ${CommentStore.total()} comments")

    // ---------- screen checks ----------

    /** Last lines of text in the comment list. If this changes, the list moved or grew. */
    private fun signature(root: AccessibilityNodeInfo): String {
        val list = biggestScrollable(root) ?: root
        val toks = ArrayList<String>()
        walk(list) { n ->
            val t = n.text?.toString()
            if (!t.isNullOrBlank() && t.length < 200) toks.add(t)
        }
        return toks.takeLast(12).joinToString("|")
    }

    private fun hasSpinner(root: AccessibilityNodeInfo): Boolean {
        var found = false
        walk(root) { n ->
            if (!found && n.className?.toString()?.contains("ProgressBar") == true && n.isVisibleToUser)
                found = true
        }
        return found
    }

    // ---------- actions ----------

    private fun tapExpanders(root: AccessibilityNodeInfo): Int {
        var taps = 0
        val r = Rect()
        walk(root) { n ->
            if (taps >= 3) return@walk
            val s = (n.text ?: n.contentDescription)?.toString()?.trim() ?: return@walk
            if (s.length > 50 || s.startsWith("hide", true)) return@walk
            if (s.equals("see more", true) || s.equals("see less", true)) return@walk  // text expanders, skip
            if (!expandRx.containsMatchIn(s)) return@walk
            val target = clickableAncestor(n) ?: return@walk
            target.getBoundsInScreen(r)
            val key = "$s@${r.top}"
            if (!tappedKeys.add(key)) return@walk   // already tried this one on this screen
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) taps++
        }
        return taps
    }

    private fun scrollDown(root: AccessibilityNodeInfo) {
        val list = biggestScrollable(root)
        if (list == null || !list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) swipeUp()
    }

    /** Small scroll up then down. Often makes Facebook load the next batch. */
    private fun jiggle(root: AccessibilityNodeInfo) {
        val list = biggestScrollable(root)
        if (list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true) {
            h.postDelayed({ if (running) svc.rootInActiveWindow?.let { scrollDown(it) } }, 500)
        } else swipeUp()
    }

    private fun swipeUp() {
        val dm = svc.resources.displayMetrics
        val x = dm.widthPixels * 0.75f              // right side, away from the overlay panel
        val path = Path().apply {
            moveTo(x, dm.heightPixels * 0.75f)
            lineTo(x, dm.heightPixels * 0.30f)
        }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 400))
            .build()
        svc.dispatchGesture(g, null, null)
    }

    // ---------- helpers ----------

    private fun clickableAncestor(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur.isClickable) return cur
            cur = cur.parent; depth++
        }
        return null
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

    private fun walk(n: AccessibilityNodeInfo?, depth: Int = 0, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null || depth > 40) return
        f(n)
        for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, f)
    }
}
