/*package com.example.commenttracker

import android.os.SystemClock

enum class TrackMode { POST, LIVE, REPLAY }

object SmartCounter {
    private val best = HashMap<String, Int>()            // fingerprint -> max seen in one screen
    private val sample = HashMap<String, ParsedComment>()
    private var firstScan = true

    // Fast-scroll helpers
    private var prevBases: Set<String> = emptySet()
    private var lastWindow: List<String> = emptyList()
    private var lastIngestAt = 0L
    private var gap = false

    @Synchronized
    fun reset() {
        best.clear(); sample.clear(); firstScan = true
        prevBases = emptySet(); lastWindow = emptyList(); gap = false
    }

    /** True once if a skipped section was detected since the last call. */
    @Synchronized
    fun consumeGap(): Boolean { val g = gap; gap = false; return g }

    /** Returns only comments that are genuinely new. Safe to scroll in any direction. */
    @Synchronized
    fun ingest(window: List<ParsedComment>, mode: TrackMode): List<ParsedComment> {
        if (window.isEmpty()) return emptyList()

        val bases = window.map { "${it.author.trim()}|${it.text.trim()}" }

        // Same screen as last snapshot means nothing to do (saves CPU at 60 scans/sec)
        if (bases == lastWindow) return emptyList()

        // Gap check: two quick snapshots with zero comments in common means we skipped some
        val now = SystemClock.uptimeMillis()
        if (prevBases.isNotEmpty() && bases.size >= 2 &&
            now - lastIngestAt < 400 && bases.none { it in prevBases }) {
            gap = true
        }
        prevBases = bases.toSet()
        lastWindow = bases
        lastIngestAt = now

        val seenNow = HashMap<String, Int>()
        var prev = "^"

        window.forEachIndexed { i, c ->
            val base = bases[i]
            val key = when (mode) {
                TrackMode.POST   -> base
                TrackMode.REPLAY -> c.videoSec?.let { "$base|t$it" } ?: "$base|$prev"
                TrackMode.LIVE   -> "$base|$prev"
            }
            // Top row's real neighbor is off-screen, so skip it after the first scan
            val trustworthy = firstScan || i > 0 || mode == TrackMode.POST ||
                    (mode == TrackMode.REPLAY && c.videoSec != null)
            if (trustworthy) {
                seenNow[key] = (seenNow[key] ?: 0) + 1
                sample[key] = c
            }
            prev = base
        }
        firstScan = false

        val fresh = mutableListOf<ParsedComment>()
        seenNow.forEach { (k, n) ->
            val had = best[k] ?: 0
            if (n > had) {
                repeat(n - had) { fresh.add(sample.getValue(k)) }*/
                best[k] = n
            }
        }
        return fresh
    }
}
