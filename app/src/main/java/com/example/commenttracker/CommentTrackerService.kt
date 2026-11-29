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
            if (SystemClock.uptimeMillis() - lastScroll
