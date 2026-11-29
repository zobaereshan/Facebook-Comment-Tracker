package com.example.commenttracker

import android.view.accessibility.AccessibilityNodeInfo

object LiveCommentParser {
    // Matches replay timestamps like 1:23 or 1:02:45
    private val stampRx = Regex("""^(\d{1,2}:)?\d{1,2}:\d{2}$""")

    fun toSec(s: String): Int =
        s.split(":").map { it.toIntOrNull() ?: 0 }.fold(0) { acc, v -> acc * 60 + v }

    fun isLiveScreen(root: AccessibilityNodeInfo?): Boolean {
        val all = CommentParser.flatten(root)
        return all.any { it == "LIVE" || it.contains("watching", true) } &&
                all.any { it.contains("comment", true) }
    }

    private fun biggestList(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        var best: AccessibilityNodeInfo? = if (n.isScrollable) n else null
        for (i in 0 until n.childCount) {
            val c = biggestList(n.getChild(i))
            if (c != null && c.childCount > (best?.childCount ?: -1)) best = c
        }
        return best
    }

    // Each row = [Author, Text, (optional replay stamp)]
    fun parse(root: AccessibilityNodeInfo?): List<ParsedComment> {
        val list = biggestList(root) ?: return emptyList()
        return (0 until list.childCount).mapNotNull { i ->
            val t = CommentParser.flatten(list.getChild(i))
            val stamp = t.firstOrNull { stampRx.matches(it) }?.let { toSec(it) }
            val clean = t.filterNot { stampRx.matches(it) || it == "Like" || it == "Reply" }
            if (clean.size >= 2) ParsedComment(clean[0], clean[1], stamp) else null
        }
    }
}