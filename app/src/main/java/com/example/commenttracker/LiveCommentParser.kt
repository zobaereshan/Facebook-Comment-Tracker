package com.example.commenttracker

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

object LiveCommentParser {

    fun parse(root: AccessibilityNodeInfo): List<RawComment> {
        val list = findList(root) ?: root
        val out = mutableListOf<RawComment>()
        for (i in 0 until list.childCount) {
            val row = list.getChild(i) ?: continue
            val tokens = mutableListOf<String>()
            CommentParser.collect(row, tokens, 0)
            val clean = tokens.map { it.trim() }.filter { !CommentParser.isNoise(it) }
            if (CommentParser.DEBUG_DUMP) Log.d("CommentTracker", "LIVE row: $clean")
            if (clean.size >= 2 && CommentParser.looksLikeName(clean[0])) {
                out += RawComment(clean[0], null, clean.drop(1).joinToString(" "))
            }
        }
        // Fallback when Facebook doesn't expose rows: use the Posts logic
        return out.ifEmpty { CommentParser.parse(root) }
    }

    /** Finds the deepest scrollable list, which is the chat. */
    private fun findList(n: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
        if (n == null || depth > 40) return null
        for (i in 0 until n.childCount) {
            findList(n.getChild(i), depth + 1)?.let { return it }
        }
        return if (n.isScrollable && n.childCount > 1) n else null
    }
}
