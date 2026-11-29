package com.example.commenttracker

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

data class RawComment(val name: String, val time: String?, val body: String)

object CommentParser {
    var DEBUG_DUMP = false

    val timeRx = Regex(
        """^(just now|now|yesterday.*|\d+\s?(s|m|h|d|w|y|sec|secs|min|mins|hr|hrs|hour|hours|day|days|wk|wks|week|weeks|yr|yrs)( ago)?|\d{1,2}:\d{2}.*|[A-Z][a-z]{2,8} \d{1,2}.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val noise = setOf(
        "like", "reply", "share", "comment", "comments", "edited", "author",
        "top fan", "follow", "send", "most relevant", "all comments", "newest",
        "see translation", "see more", "see original", "hide", "·", "…"
    )
    private val noiseRx = Regex(
        """^((view|see|load|hide|write)\b.*|\d+|\d+\s*(likes?|reactions?|repl(y|ies)|comments?))$""",
        RegexOption.IGNORE_CASE
    )

    fun isNoise(s: String) = s.length < 1 || s.lowercase() in noise || noiseRx.matches(s)

    fun parse(root: AccessibilityNodeInfo): List<RawComment> {
        val out = mutableListOf<RawComment>()
        walk(root) { n ->
            val t = (n.text ?: n.contentDescription)?.toString()?.trim() ?: return@walk
            if (!t.equals("reply", true)) return@walk
            extract(n)?.let { out += it }
        }
        if (DEBUG_DUMP) out.forEach { Log.d("CommentParser", "${it.name} | ${it.time}") }
        return out
    }

    private fun extract(replyBtn: AccessibilityNodeInfo): RawComment? {
        var box: AccessibilityNodeInfo? = replyBtn.parent
        repeat(4) {
            val node = box ?: return null
            val texts = mutableListOf<String>()
            collect(node, texts)
            val time = texts.firstOrNull { timeRx.matches(it) }
            val clean = texts.filter { !isNoise(it) && !timeRx.matches(it) }
            if (clean.isNotEmpty() && (clean.size >= 2 || time != null)) {
                return RawComment(clean[0], time, clean.drop(1).joinToString(" "))
            }
            box = node.parent
        }
        return null
    }

    private fun collect(n: AccessibilityNodeInfo?, into: MutableList<String>, d: Int = 0) {
        if (n == null || d > 12) return
        (n.text ?: n.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { into += it }
        for (i in 0 until n.childCount) collect(n.getChild(i), into, d + 1)
    }

    fun walk(n: AccessibilityNodeInfo?, d: Int = 0, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null || d > 40) return
        f(n); for (i in 0 until n.childCount) walk(n.getChild(i), d + 1, f)
    }
}
