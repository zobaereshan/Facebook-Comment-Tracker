package com.example.commenttracker

data class ParsedComment(val author: String, val text: String, val videoSec: Int? = null)
data class TimedComment(val author: String, val text: String, val offsetSec: Int)

object CommentStore {
    var postLabel = "post"; private set
    var sessionStart = 0L; private set
    var liveMode = false; private set

    private val seen = HashSet<String>()
    private val counts = HashMap<String, Int>()
    private val timed = mutableListOf<TimedComment>()
    private var lastWindow: List<String> = emptyList()

    @Synchronized fun reset(label: String = "post") {
        postLabel = label; seen.clear(); counts.clear(); timed.clear()
        lastWindow = emptyList(); liveMode = false
    }

    // Posts: comments are stable, so dedupe by author|text
    @Synchronized fun add(list: List<ParsedComment>) = list.forEach {
        if (seen.add("${it.author}|${it.text}")) counts.merge(it.author, 1, Int::plus)
    }

    @Synchronized fun startLiveSession(label: String = "live") {
        reset(label); liveMode = true; sessionStart = System.currentTimeMillis()
    }

    @Synchronized fun endLiveSession() { liveMode = false }

    // Live: repeats are legit, so dedupe by window overlap instead
    @Synchronized fun addLiveWindow(list: List<ParsedComment>) {
        val keys = list.map { "${it.author}|${it.text}" }
        var overlap = 0
        for (k in minOf(keys.size, lastWindow.size) downTo 1) {
            if (lastWindow.takeLast(k) == keys.take(k)) { overlap = k; break }
        }
        val now = ((System.currentTimeMillis() - sessionStart) / 1000).toInt()
        list.drop(overlap).forEach {
            counts.merge(it.author, 1, Int::plus)
            timed += TimedComment(it.author, it.text, it.videoSec ?: now)
        }
        if (keys.isNotEmpty()) lastWindow = keys
    }
    @Synchronized
    fun addFresh(fresh: List<ParsedComment>) {
        val nowSec = ((System.currentTimeMillis() - sessionStart) / 1000).toInt()
        fresh.forEach { c ->
            val a = c.author.trim()
            counts.merge(a, 1, Int::plus)
            timed += TimedComment(a, c.text.trim(), c.videoSec ?: nowSec)
        }
    }

    @Synchronized fun ranking(): List<Pair<String, Int>> =
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }

    @Synchronized fun total() = counts.values.sum()
    @Synchronized fun timedSnapshot() = timed.toList()
    @Synchronized fun sessionInfo() = Triple(postLabel, sessionStart, timed.toList())
}