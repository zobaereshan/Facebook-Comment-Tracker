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
    private var pastAttendance: Map<String, Int> = emptyMap()
    private val greeted = mutableSetOf<String>()
    private val fbPackages = setOf("com.facebook.katana", "com.facebook.lite")

    // Fast-scroll state
    private var listNode: AccessibilityNodeInfo? = null
    private var lastScrollAt = 0L
    private var sampling = false
    private var lastTo = -1
    private var skipped = 0
    private var greeting: String? = null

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
        overlay = OverlayManager(this) { turbo.toggle() }
        turbo = TurboScroller(this, { scan() }) { running, msg -> overlay.setTurbo(running, msg) }
        overlay.show()
    }

    fun onLiveSessionStarted() {
        pastAttendance = RegularsAnalyzer.attendance(SessionArchive.loadAll(this))
        greeted.clear()
        greeting = null
        skipped = 0
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.packageName?.toString() !in fbPackages) return
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                e.source?.let { listNode = it }   // remember the list being scrolled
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

    /** Reads the comments on screen. Returns true if anything new was counted. */
    private fun scan(): Boolean {
        val root = rootInActiveWindow
        val list = listNode?.takeIf { it.refresh() && it.childCount > 0 }
        val mode = ModeManager.mode

        fun parse(n: AccessibilityNodeInfo) =
            if (mode == TrackMode.POST) CommentParser.parse(n) else LiveCommentParser.parse(n)

        // Parse only the list (fast). If that finds nothing, fall back to the whole screen.
        var parsed = list?.let { parse(it) }.orEmpty()
        if (parsed.isEmpty() && root != null) parsed = parse(root)
        if (parsed.isEmpty()) return false

        if (mode != TrackMode.POST) checkRegulars(parsed)

        val fresh = SmartCounter.ingest(parsed, mode)
        if (fresh.isEmpty()) return false

        CommentStore.addFresh(fresh)
        pushOverlay()
        return true
    }

    /** Detects rows that flew past without ever being read. */
    private fun checkGap(e: AccessibilityEvent) {
        if (e.fromIndex < 0) return   // Facebook doesn't always report indexes
        if (lastTo >= 0 && e.fromIndex > lastTo + 1) {
            skipped += e.fromIndex - lastTo - 1
            pushOverlay()
        }
        lastTo = e.toIndex
    }

    /** "👋 John's back" alert for regulars during lives and replays. */
    private fun checkRegulars(parsed: List<ParsedComment>) {
        val a = parsed.map { it.author }
            .firstOrNull { it !in greeted && (pastAttendance[it] ?: 0) >= 2 } ?: return
        greeted += a
        greeting = "👋 $a's back, stream #${pastAttendance.getValue(a) + 1}"
        pushOverlay()
    }

    private fun pushOverlay() {
        val header = buildString {
            append("${ModeManager.label()} · ${CommentStore.total()} comments")
            greeting?.let { append("\n$it") }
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