package com.example.commenttracker

import android.view.accessibility.AccessibilityNodeInfo

object CommentGate {
    val FB = setOf("com.facebook.katana", "com.facebook.lite")

    // Text that only shows up inside a comment section
    private val MARKERS = listOf(
        "write a comment", "comment as", "add a comment",
        "most relevant", "all comments", "newest", "top comments",
        "say something", "write a reply", "reply as"
    )

    fun isFacebook(root: AccessibilityNodeInfo?): Boolean =
        root?.packageName?.toString() in FB

    fun isCommentSection(root: AccessibilityNodeInfo?): Boolean {
        if (!isFacebook(root)) return false
        var hit = false
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null || hit || d > 40) return
            val s = listOfNotNull(n.text, n.contentDescription, n.hintText)
                .joinToString(" ").lowercase()
            if (s.isNotEmpty() && s.length < 80 && MARKERS.any { s.contains(it) }) { hit = true; return }
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        return hit
    }
}
