package com.example.commenttracker

object CommentStore {
    private class Person(var count: Int = 0, var time: String? = null)

    private val people = LinkedHashMap<String, Person>()
    private val seen = HashSet<Long>()   // fingerprints only, no text
    private var total = 0

    /** Returns true if this was a NEW comment. */
    @Synchronized
    fun add(name: String, time: String?, body: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || n.length > 60) return false
        // time is NOT in the fingerprint: "2m" turns into "3m" while you scroll
        if (!seen.add(fingerprint(n, body))) return false
        val p = people.getOrPut(n) { Person() }
        p.count++
        if (!time.isNullOrBlank()) p.time = time
        total++
        return true
    }

    fun total() = total

    fun ranking(): List<Pair<String, Int>> =
        people.entries.sortedByDescending { it.value.count }
            .map { (n, p) -> (if (p.time != null) "$n · ${p.time}" else n) to p.count }

    fun export(): String = buildString {
        appendLine("Total comments: $total")
        ranking().forEachIndexed { i, (n, c) -> appendLine("${i + 1}. $n — $c") }
    }

    @Synchronized
    fun reset() { people.clear(); seen.clear(); total = 0 }

    private fun fingerprint(n: String, body: String): Long {
        var h = 1125899906842597L
        for (c in "$n|${body.trim().lowercase()}") h = 31 * h + c.code
        return h
    }
}
