/*package com.example.commenttracker

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RegularsAnalyzer {
    data class Row(
        val author: String,
        val badge: String,
        val streams: Int,
        val attendancePct: Int,
        val totalComments: Int,
        val avgPerStream: String,
        val streak: Int,
        val firstSeen: String,
        val lastSeen: String
    )

    // name -> how many past lives they commented in (used for the "👋 back" greeting)
    fun attendance(sessions: List<SessionArchive.Session>): Map<String, Int> =
        sessions.flatMap { it.counts.keys }.groupingBy { it }.eachCount()

    fun analyze(sessions: List<SessionArchive.Session>): List<Row> {
        if (sessions.isEmpty()) return emptyList()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val total = sessions.size
        val names = sessions.flatMap { it.counts.keys }.toSet()

        return names.map { name ->
            val present = sessions.map { name in it.counts }
            val attended = present.count { it }
            val comments = sessions.sumOf { it.counts[name] ?: 0 }
            val streak = present.reversed().takeWhile { it }.size
            val sinceLast = present.reversed().takeWhile { !it }.size
            val first = sessions.first { name in it.counts }.start
            val last = sessions.last { name in it.counts }.start

            Row(
                author = name,
                badge = badgeFor(attended, total, streak, sinceLast),
                streams = attended,
                attendancePct = attended * 100 / total,
                totalComments = comments,
                avgPerStream = "%.1f".format(Locale.US, comments.toDouble() / attended),
                streak = streak,
                firstSeen = fmt.format(Date(first)),
                lastSeen = fmt.format(Date(last))
            )
        }.sortedWith(compareByDescending<Row> { it.streams }.thenByDescending { it.totalComments })
    }

    private fun badgeFor(attended: Int, total: Int, streak: Int, sinceLast: Int): String {
        val rate = attended.toDouble() / total
        return when {
            total >= 3 && rate >= 0.8 && sinceLast == 0 -> "👑 Ride or Die"
            streak >= 3                                 -> "🔥 On a Streak"
            attended >= 3 && sinceLast >= 3             -> "👻 Ghosted"*/
            attended == 1 && sinceLast == 0             -> "🆕 New Face"
            rate >= 0.5                                 -> "⭐ Regular"
            else                                        -> "👀 Drop-in"
        }
    }
}
