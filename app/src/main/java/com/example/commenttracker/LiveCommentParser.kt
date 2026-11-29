package com.example.commenttracker

import android.view.accessibility.AccessibilityNodeInfo

object LiveCommentParser {
    fun parse(root: AccessibilityNodeInfo): List<RawComment> {
        val list = biggestList(root) ?: return emptyList()
        val out = mutableListOf<RawComment>()
        for (i in 0 until list.childCount) {
            val texts = mutableListOf<String>()
            collect(list.getChild(i), texts)
            val time = texts.firstOrNull { CommentParser.timeRx.matches(it) }
            val clean = texts.filter { !CommentParser.isNoise(it) && !CommentParser.timeRx.matches(it) }
            if (clean.size >= 2) out += RawComment(clean[0], time, clean.drop(1).joinToString(" "))
        }
        return out
    }

    private fun collect(n: AccessibilityNodeInfo?, into: MutableList<String>, d: Int = 0) {
        if (n == null || d > 10) return
        (n.text ?: n.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { into += it }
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
