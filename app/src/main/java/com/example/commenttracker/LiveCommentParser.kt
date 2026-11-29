package com.example.commenttracker

import android.view.accessibility.AccessibilityNodeInfo

object LiveCommentParser {

    private val timeRx = Regex(
        """^(just now|now|\d+\s?(s|m|h|d|w|y|sec|min|mins|hr|hrs)( ago)?)$""",
        RegexOption.IGNORE_CASE
    )

    private val junkExact = setOf(
        "like", "reply", "share", "comment", "comments", "send", "follow",
        "top fan", "star sender", "author", "edited", "most relevant",
        "all comments", "newest", "see more", "see translation", "hide",
        "write a comment…", "write a comment...", "·", "•", "…", "live"
    )

    private val junkRx = Regex(
        """^((view|see|load|hide|write)\b.*|\d+|\d+\s*(likes?|reactions?|repl(y|ies)|comments?|views?|watching))$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(root: AccessibilityNodeInfo): List<RawComment> {
        val list = biggestList(root) ?: return emptyList()
        val out = mutableListOf<RawComment>()
        for (i in 0 until list.childCount) {
            val texts = mutableListOf<String>()
            collect(list.getChild(i), texts)

            // split "Name · 2m" style tokens
            val tokens = texts.flatMap { it.split("·", "•") }
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val time = tokens.firstOrNull { timeRx.matches(it) } ?: ""
            val clean = tokens.filter { !isJunk(it) && !timeRx.matches(it) }

            if (clean.size >= 2 && looksLikeName(clean[0])) {
                out += RawComment(clean[0], time, clean.drop(1).joinToString(" "))
            }
        }
        return out
    }

    private fun isJunk(s: String) = s.lowercase() in junkExact || junkRx.matches(s)

    private fun looksLikeName(s: String): Boolean =
        s.length in 2..60 &&
        s.any { it.isLetter() } &&
        !s.contains("http", true) &&
        s.count { it == ' ' } <= 5

    private fun collect(n: AccessibilityNodeInfo?, into: MutableList<String>, d: Int = 0) {
        if (n == null || d > 10) return
        (n.text ?: n.contentDescription)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let { into += it }
        for (i in 0 until n.childCount) collect(n.getChild(i), into, d + 1)
    }

    private fun biggestList(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        n ?: return null
        var best = if (n.isScrollable) n else null
        for (i in 0 until n.childCount) {
            val c = biggestList(n.getChild(i))
            if (c != null && c.childCount > (best?.childCount ?: -1)) best = c
        }
        return best
    }
}
