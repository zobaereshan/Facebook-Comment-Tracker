package com.example.commenttracker

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

object CommentParser {
    var DEBUG_DUMP = false
    private val timeRx = Regex("^(\\d+\\s?[smhdwy]|Just now|\\d+\\s?(min|hr|wk)s?)$", RegexOption.IGNORE_CASE)
    private val junk = setOf("Like", "Reply", "Edited", "Author", "Top fan", "Follow")

    fun flatten(n: AccessibilityNodeInfo?, out: MutableList<String> = mutableListOf(), d: Int = 0): MutableList<String> {
        n ?: return out
        val t = (n.text ?: n.contentDescription)?.toString()?.trim()
        if (!t.isNullOrEmpty()) {
            out += t
            if (DEBUG_DUMP) Log.d("CommentParser", "${"  ".repeat(d)}[${n.viewIdResourceName}] $t")
        }
        for (i in 0 until n.childCount) flatten(n.getChild(i), out, d + 1)
        return out
    }

    // Typical layout: Author, Text, Time, Like, Reply
    fun parse(root: AccessibilityNodeInfo?): List<ParsedComment> {
        val s = flatten(root).filter { it !in junk || it == "Reply" }
        val res = mutableListOf<ParsedComment>()
        for (i in s.indices) {
            if (s[i] != "Reply") continue
            val t = (i - 1 downTo maxOf(0, i - 3)).firstOrNull { timeRx.matches(s[it]) } ?: continue
            if (t >= 2) res += ParsedComment(s[t - 2], s[t - 1])
        }
        return res
    }
}