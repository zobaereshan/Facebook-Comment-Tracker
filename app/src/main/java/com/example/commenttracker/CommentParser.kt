package com.example.commenttracker

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/** Body is used only for the fingerprint in CommentStore and is never saved. */
data class RawComment(val name: String, val time: String?, val body: String)

object CommentParser {
    @Volatile var DEBUG_DUMP = false

    // "2m", "3 h", "1d", "5w", "1y", "Just now", "Yesterday"
    private val TIME = Regex(
        """^(\d+\s?(s|m|h|d|w|y|min|mins|hr|hrs|sec|secs)|just now|yesterday)$""",
        RegexOption.IGNORE_CASE
    )
    private val ACTIONS = setOf("like", "reply", "respond", "react", "share", "send")
    private val NOISE = listOf(
        "top fan", "author", "follow", "following", "most relevant", "newest", "all comments",
        "write a comment", "write a reply", "comment as", "reply as", "view more", "view previous",
        "see translation", "see original", "rate this translation", "edited", "hide",
        "replied", "more replies", "see more", "load more", "translated", "pinned",
        "rising fan", "valued commenter", "admin", "moderator"
    )

    fun parse(root: AccessibilityNodeInfo): List<RawComment> {
        val tokens = mutableListOf<String>()
        collect(root, tokens, 0)
        if (DEBUG_DUMP) Log.d("CommentTracker", "POSTS tokens: $tokens")
        return build(tokens)
    }

    /** Flattens the screen into text lines, top to bottom. */
    internal fun collect(n: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (n == null || depth > 40) return
        if (n.isVisibleToUser) {
            val t = n.text?.toString()?.trim()
            val d = n.contentDescription?.toString()?.trim()
            when {
                !t.isNullOrEmpty() -> out += t
                // Lite and some katana builds pack a whole row into one description
                !d.isNullOrEmpty() && n.childCount == 0 -> out += splitDesc(d)
            }
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            collect(c, out, depth + 1)
        }
    }

    private fun splitDesc(d: String): List<String> =
        if (d.contains(", ") && ACTIONS.any { d.lowercase().contains(it) })
            d.split(", ").map { it.trim() }.filter { it.isNotEmpty() }
        else listOf(d)

    internal fun isNoise(s: String): Boolean {
        val l = s.lowercase()
        if (s.length <= 1) return true
        if (s.all { it.isDigit() || it == ',' || it == '.' || it == 'K' || it == 'M' }) return true
        if (s == "·" || s.startsWith("· ")) return true
        return NOISE.any { l == it || l.startsWith(it) }
    }

    internal fun looksLikeName(s: String): Boolean =
        s.length in 2..60 && '\n' !in s && s.first().isLetter() &&
            !TIME.matches(s) && s.lowercase() !in ACTIONS && !isNoise(s)

    /**
     * Facebook rows read: Name, body…, time, Like, Reply.
     * Replies use the same layout, so they count too.
     */
    private fun build(tokens: List<String>): List<RawComment> {
        val out = mutableListOf<RawComment>()
        val buf = mutableListOf<String>()
        var time: String? = null

        fun emit() {
            if (buf.size >= 2 && looksLikeName(buf[0])) {
                out += RawComment(buf[0], time, buf.drop(1).joinToString(" "))
            }
            buf.clear(); time = null
        }

        for (raw in tokens) {
            val s = raw.trim()
            val l = s.lowercase()
            when {
                TIME.matches(s) -> { time = s; emit() }
                l in ACTIONS -> emit()
                isNoise(s) -> Unit
                else -> buf += s
            }
        }
        return out.distinct()
    }
}
