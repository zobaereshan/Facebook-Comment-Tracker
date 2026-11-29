package com.example.commenttracker

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.Choreographer
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CommentTrackerService : AccessibilityService() {
    companion object {
        var instance: CommentTrackerService? = null
            private set
    }

    var sessionActive = false
        private set

    private var overlay: OverlayManager? = null
    private lateinit var turbo: TurboScroller

    // Fast-scroll state
    private var listNode: AccessibilityNodeInfo? = null
    private var lastScrollAt = 0L
    private var sampling = false
    private var lastTo = -1
    private var skipped = 0

    // Comment-section gate (cached so we don't walk the tree every frame)
    private var inComments = false
    private var gateCheckedAt = 0L

    // Reads the screen once per frame (~16ms) while a scroll is happening
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(t: Long) {
            if (!sessionActive) { sampling = false; return }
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
        super.onServiceConnected()
        instance = this
        turbo = TurboScroller(this, { scan() }) { running, msg -> overlay?.setTurbo(running, msg) }
        ModeManager.onModeChanged = {
            if (turbo.running) turbo.stop("⏹️ Mode changed")
            skipped = 0; lastTo = -1
            pushOverlay()
        }
        // No panel here. It appears only after ▶ Start.
    }

    fun startSession() {
        if (sessionActive) return
        sessionActive = true
        skipped = 0; lastTo = -1; listNode = null
        inComments = false; gateCheckedAt = 0L
        overlay = OverlayManager(this) {
            if (ModeManager.mode == ModeManager.Mode.LIVE)
                overlay?.setTurbo(false, "🔴 Live chat scrolls itself. Switch to 📝 Posts after it ends.")
            else turbo.toggle()
        }.also { it.show() }
        pushOverlay()
    }

    fun stopSession() {
        sessionActive = false
        Choreographer.getInstance().removeFrameCallback(frame)
        sampling = false
        listNode = null
        if (::turbo.isInitialized && turbo.running) turbo.stop("⏹️ Session stopped")
        overlay?.hide()
        overlay = null
    }

    /** Kept so old MainActivity buttons still compile. */
    fun onLiveSessionStarted() { skipped = 0; lastTo = -1 }

    /** True only on a Facebook comment section. Re-checked at most every 300ms. */
    private fun gate(root: AccessibilityNodeInfo?, force: Boolean = false): Boolean {
        val now = SystemClock.uptimeMillis()
        if (force || now - gateCheckedAt > 300) {
            val was = inComments
            inComments = CommentGate.isCommentSection(root)
            gateCheckedAt = now
            if (was != inComments) pushOverlay()   // flip between 💤 and counting
        }
        return inComments
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (!sessionActive || e == null) return                          // not started → read nothing
        if (e.packageName?.toString() !in CommentGate.FB) return         // not Facebook → read nothing

        val windowChanged = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (!gate(rootInActiveWindow, force = windowChanged)) return     // Facebook, but not comments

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
        if (!sessionActive) return false
        val root = rootInActiveWindow ?: return false
        if (!gate(root)) return false   // second lock: Turbo calls scan() directly

        val list = listNode?.takeIf { it.refresh() && it.childCount > 0 }

        fun parse(n: AccessibilityNodeInfo): List<RawComment> =
            if (ModeManager.mode == ModeManager.Mode.LIVE) LiveCommentParser.parse(n)
            else CommentParser.parse(n)

        // Parse only the list (fast). If that finds nothing, read the whole screen.
        var items = list?.let { parse(it) }.orEmpty()
        if (items.isEmpty()) items = parse(root)
        if (items.isEmpty()) return false

        val added = CommentStore.addScreen(items) > 0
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
        val o = overlay ?: return
        val header = buildString {
            append("${ModeManager.label()} · ${CommentStore.total()} comments")
            if (!inComments) append("\n💤 Waiting for a Facebook comment section")
            if (skipped > 0) append("\n⚠️ ~$skipped rows flew by unread, scroll back over them")
        }
        o.update(header, CommentStore.ranking().take(10), CommentStore.spamRanking().take(5))
    }

    override fun onInterrupt() {
        if (::turbo.isInitialized && turbo.running) turbo.stop("⏹️ Turbo stopped")
    }

    override fun onDestroy() {
        stopSession()
        ModeManager.onModeChanged = null
        instance = null
        super.onDestroy()
    }
}
