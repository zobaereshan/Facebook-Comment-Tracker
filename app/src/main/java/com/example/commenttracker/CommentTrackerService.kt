package com.example.commenttracker

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.Choreographer
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CommentTrackerService : AccessibilityService() {
    companion object { var instance: CommentTrackerService? = null }

    private lateinit var overlay: OverlayManager
    private lateinit var turbo: TurboScroller
    private val fbPackages = setOf("com.facebook.katana", "com.facebook.lite")

    // Fast-scroll state
    private var listNode: AccessibilityNodeInfo? = null
    private var lastScrollAt = 0L
    private var sampling = false
    private var lastTo = -1
    private var skipped = 0

    // Reads the screen once per frame (~16ms) while a scroll is happening
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            scan()
            if (SystemClock.uptimeMillis() - lastScrollAt < 400) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                sampling = false
                scan()   // one final read after the list stops
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        overlay = OverlayManager(this) {
            if (ModeManager.mode == ModeManager.Mode.LIVE)
                overlay.setTurbo(false, "🔴 Live chat scrolls itself. Switch to 📝 Posts after it ends.")
            else turbo.toggle()
        }
        turbo = TurboScroller(this, { scan() }) { running, msg -> overlay.setTurbo(running, msg) }
        ModeManager.onModeChanged = {
            if (turbo.running) turbo.stop("⏹️ Mode changed")
            skipped = 0; lastTo = -1
            pushOverlay()
        }
        overlay.show()
        pushOverlay()
    }

    /** Kept so old MainActivity buttons still compile. Does nothing now. */
    fun onLiveSessionStarted() { skipped = 0; lastTo = -1 }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.packageName?.toString() !in fbPackages) return
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                e.source?.let { listNode = it }
                lastScrollAt = SystemClock.uptimeMillis()
                checkGap(e)
                if (!sampling) {
                    sampling = true
                    Choreographer.getInstance().postFrameCallback(frame)
                }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                listNode = null
                lastTo = -1
                skipped = 0
                scan()
            }
            else -> if (!sampling) scan()
        }
    }

    /** Reads comments on screen. Returns true if anything new was counted. */
    private fun scan(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() !in fbPackages) return false
        val list = listNode?.takeIf { it.refresh() && it.childCount > 0 }

        fun parse(n: AccessibilityNodeInfo): List<RawComment> =
            if (ModeManager.mode == ModeManager.Mode.LIVE) LiveCommentParser.parse(n)
            else CommentParser.parse(n)

        // Parse only the list (fast). If that finds nothing, read the whole screen.
        var items = list?.let { parse(it) }.orEmpty()
        if (items.isEmpty()) items = parse(root)
        if (items.isEmpty()) return false

        var added = false
        for (c in items) if (CommentStore.add(c.name, c.time, c.body)) added = true
        if (added) pushOverlay()
        return added
    }

    /** Detects rows that flew past without being read. */
    private fun checkGap(e: AccessibilityEvent) {
        if (e.fromIndex < 0) return   // Facebook doesn't always report indexes
        if (lastTo >= 0 && e.fromIndex > lastTo + 1) {
            skipped += e.fromIndex - lastTo - 1
            pushOverlay()
        }
        lastTo = e.toIndex
    }

    private fun pushOverlay() {
        if (!::overlay.isInitialized) return
        val header = buildString {
            append("${ModeManager.label()} · ${CommentStore.total()} comments")
            if (skipped > 0) append("\n⚠️ ~$skipped rows flew by unread, scroll back over them")
        }
        overlay.update(header, CommentStore.ranking().take(10))
    }

    override fun onInterrupt() {
        if (::turbo.isInitialized && turbo.running) turbo.stop("⏹️ Turbo stopped")
    }

    override fun onDestroy() {
        Choreographer.getInstance().removeFrameCallback(frame)
        if (::turbo.isInitialized && turbo.running) turbo.stop("⏹️ Turbo stopped")
        if (::overlay.isInitialized) overlay.hide()
        instance = null
        super.onDestroy()
    }
}
