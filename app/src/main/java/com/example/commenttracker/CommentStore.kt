package com.example.commenttracker

object CommentStore {
    /** true = spam repeats also add to the total and per-person counts. */
    @Volatile var COUNT_SPAM_IN_TOTAL = true

    private class Person(var count: Int = 0, var time: String? = null)
    private class Spam(val name: String, val word: String, var times: Int)

    private val people = LinkedHashMap<String, Person>()
    private val best = HashMap<Long, Int>()          // fingerprint -> most copies seen on one screen
    private val spam = LinkedHashMap<Long, Spam>()   // only repeated messages
    private var total = 0

    /** Feed one whole screen at a time. Returns how many new comments were counted. */
    @Synchronized
    fun addScreen(screen: List<RawComment>): Int {
        val groups = LinkedHashMap<Long, MutableList<RawComment>>()
        for (c in screen) {
            val n = c.name.trim()
            if (n.isEmpty() || n.length > 60) continue
            // time is NOT in the fingerprint: "2m" turns into "3m" while you scroll
            groups.getOrPut(fingerprint(n, c.body)) { mutableListOf() }.add(c)
        }

        var fresh = 0
        for ((fp, copies) in groups) {
            val had = best[fp] ?: 0
            val now = copies.size
            if (now <= had) continue                 // already counted, e.g. after scrolling back
            best[fp] = now

            val first = copies.first()
            val n = first.name.trim()
            val p = people.getOrPut(n) { Person() }
            copies.firstNotNullOfOrNull { it.time?.takeIf(String::isNotBlank) }?.let { p.time = it }

            val newCopies = now - had
            val counted = if (COUNT_SPAM_IN_TOTAL) newCopies else if (had == 0) 1 else 0
            p.count += counted
            total += counted

            if (now >= 2) {
                spam.getOrPut(fp) { Spam(n, word(first.body), now) }.times = now
            }
            fresh += newCopies
        }
        return fresh
    }

    /** Single-comment version, kept so older calls still compile. */
    fun add(name: String, time: String?, body: String): Boolean =
        addScreen(listOf(RawComment(name, time, body))) > 0

    @Synchronized fun total() = total

    @Synchronized
    fun ranking(): List<Pair<String, Int>> =
        people.entries.sortedByDescending { it.value.count }
            .map { (n, p) -> (if (p.time != null) "$n · ${p.time}" else n) to p.count }

    /** (name, word, times), most-spammed first. */
    @Synchronized
    fun spamRanking(): List<Triple<String, String, Int>> =
        spam.values.sortedByDescending { it.times }.map { Triple(it.name, it.word, it.times) }

    @Synchronized
    fun export(): String = buildString {
        appendLine("Total comments: $total")
        ranking().forEachIndexed { i, (n, c) -> appendLine("${i + 1}. $n — $c") }
        val s = spamRanking()
        if (s.isNotEmpty()) {
            appendLine()
            appendLine("SPAM")
            s.forEachIndexed { i, (n, w, t) -> appendLine("${i + 1}. $n — \"$w\" ×$t") }
        }
    }

    @Synchronized
    fun reset() { people.clear(); best.clear(); spam.clear(); total = 0 }

    /** Short label for the spam list only, never the full comment. */
    private fun word(body: String): String {
        val b = body.trim().replace(Regex("\\s+"), " ")
        return if (b.length > 30) b.take(30) + "…" else b
    }

    private fun fingerprint(n: String, body: String): Long {
        var h = 1125899906842597L
        for (c in "$n|${body.trim().lowercase()}") h = 31 * h + c.code
        return h
    }
}
