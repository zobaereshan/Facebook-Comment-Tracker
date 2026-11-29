package com.example.commenttracker

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

object CommentParser {

    var DEBUG_DUMP = false

    data class Row(val name: String, val time: String, val body: String)

    private val IC = RegexOption.IGNORE_CASE

    // 2h, 5m, 3d, 1w, 2y, 10 mins, 3 hours ago, Just now, Yesterday
    private val timeRx = Regex(
        """^(just now|now|yesterday|\d{1,3}\s?(s|m|h|d|w|y|mo|min|mins|hr|hrs|yr|yrs)|\d{1,3}\s(second|minute|hour|day|week|month|year)s?(\sago)?)$""", IC
    )

    private val actions = setOf("like", "reply", "react", "share", "send", "edited", "see translation", "hide")

    // Badges, labels and headers. Never names.
    private val junkExact = setOf(
        "top fan", "rising fan", "star sender", "valued commenter", "conversation starter",
        "new member", "author", "admin", "moderator", "follower", "verified", "follow",
        "most relevant", "newest", "all comments", "top comments", "relevant",
        "pinned", "pinned comment", "edited", "like", "reply", "share", "send", "comment",
        "comments", "see more", "see less", "more", "see translation", "hide", "react",
        "write a comment…", "write a comment...", "write a reply…", "write a reply...",
        "live", "was live", "watching", "public", "friends", "only me"
    )

    private val junkRx = listOf(
        Regex("""^(view|see|load|show)\b.*\b(comments?|replies|reply|more|previous)\b""", IC),
        Regex("""^(write|leave) a (comment|reply)""", IC),
        Regex("""^[\d.,]+\s?[km]?$""", IC),                 // reaction / reply counts
        Regex("""^\d+\s(replies|reply|comments?|shares?|reactions?)$""", IC),
        Regex("""^.{1,60}\sreplied$""", IC),                  // "John replied"
        Regex("""^(replying to|reacted|commented on)""", IC)
    )

    // Badges glued onto names: "Juan Dela Cruz Top fan"
    private val badgeSuffix = Regex(
        """\s+(top fan|rising fan|star sender|valued commenter|conversation starter|new member|author|admin|moderator|follower)$""", IC
    )

    fun parse(root: AccessibilityNodeInfo?): List<Row> {
        root ?: return emptyList()
        val tokens = mutableListOf<String>()

        walk(root) { n ->
            // Leaves only, or nodes with their own text, so containers don't repeat children
            val raw = n.text?.toString()
                ?: if (n.childCount == 0) n.contentDescription?.toString() else null
            if (raw.isNullOrBlank() || raw.length > 500) return@walk
            raw.split('·', '•').map { it.trim() }.filter { it.isNotEmpty() }.forEach { tokens.add(it) }
        }

        if (DEBUG_DUMP) tokens.forEachIndexed { i, t -> Log.d("CommentParser", "$i: $t") }

        val out = mutableListOf<Row>()
        var segStart = 0
        var i = 0
        while (i < tokens.size) {
            if (timeRx.matches(tokens[i]) && hasActionRow(tokens, i)) {
                val from = maxOf(segStart, i - 6)               // limit lookback so captions don't leak in
                val seg = tokens.subList(from, i).filterNot { isJunk(it) }
                val nameIdx = seg.indexOfFirst { looksLikeName(it) }
                if (nameIdx >= 0) {
                    val name = seg[nameIdx].replace(badgeSuffix, "").trim()
                    val body = seg.drop(nameIdx + 1).joinToString(" ").take(300)
                    out.add(Row(name, tokens[i].lowercase(), body))
                }
                // Skip past the Like / Reply / count tokens
                var j = i + 1
                while (j < tokens.size && j <= i + 5 && (isAction(tokens[j]) || junkRx[2].matches(tokens[j]))) j++
                segStart = j
                i = j
            } else i++
        }
        return out
    }

    private fun hasActionRow(t: List<String>, i: Int): Boolean {
        for (k in i + 1..minOf(i + 3, t.size - 1)) if (isAction(t[k])) return true
        // Some layouts put Like/Reply before the time
        for (k in maxOf(0, i - 2) until i) if (isAction(t[k])) return true
        return false
    }

    private fun isAction(s: String) = s.lowercase() in actions

    private fun isJunk(s: String): Boolean {
        val l = s.lowercase()
        return l in junkExact || junkRx.any { it.containsMatchIn(s) } || timeRx.matches(s)
    }

    private fun looksLikeName(s: String): Boolean {
        val clean = s.replace(badgeSuffix, "").trim()
        if (clean.length !in 2..50 || '\n' in clean) return false
        if (clean.split(Regex("\\s+")).size !in 1..5) return false
        if (!clean.first().isLetterOrDigit()) return false
        if (clean.lowercase() in junkExact) return false
        if (clean.endsWith("?") || clean.endsWith("!") || clean.endsWith(".")) return false  // sentences, not names
        return true
    }

    private fun walk(n: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null) return
        f(n)
        for (i in 0 until n.childCount) walk(n.getChild(i), f)
    }
}
