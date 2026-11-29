/*package com.example.commenttracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object LiveExporter {
    fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun hms(s: Int) = "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    private fun dir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs() }
    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)

    fun export(ctx: Context) {
        val (label, start, comments) = CommentStore.sessionInfo()
        SessionArchive.save(ctx, label, start, comments)
        if (comments.isEmpty()) return
        val date = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date(start))

        val raw = File(dir(ctx), "live_${date}_comments.csv").apply {
            writeText(buildString {
                append("time,author,comment\n")
                comments.forEach { append("${hms(it.offsetSec)},${q(it.author)},${q(it.text)}\n") }
            })
        }

        val byAuthor = comments.groupBy { it.author }
        val perMin = comments.groupingBy { it.offsetSec / 60 }.eachCount()
        val summary = File(dir(ctx), "live_${date}_summary.csv").apply {
            writeText(buildString {
                append("author,comments,first_seen,last_seen,peak_minute\n")
                byAuthor.entries.sortedByDescending { it.value.size }.forEach { (a, l) ->
                    val peak = l.groupingBy { it.offsetSec / 60 }.eachCount().maxByOrNull { it.value }!!.key
                    append("${q(a)},${l.size},${hms(l.first().offsetSec)},${hms(l.last().offsetSec)},$peak\n")
                }
                append("\nminute,comments\n")
                perMin.toSortedMap().forEach { (m, c) -> append("$m,$c\n") }
            })
        }

        share(ctx, arrayListOf(uri(ctx, raw), uri(ctx, summary)), "Export live")
    }

    fun exportRegulars(ctx: Context) {
        val rows = RegularsAnalyzer.analyze(SessionArchive.loadAll(ctx))
        if (rows.isEmpty()) return
        val f = File(dir(ctx), "regulars_leaderboard.csv").apply {
            writeText(buildString {
                append("rank,author,badge,streams,attendance_pct,total_comments,avg_per_stream,current_streak,first_seen,last_seen\n")
                rows.forEachIndexed { i, r ->
                    append("${i + 1},${q(r.author)},${q(r.badge)},${r.streams},${r.attendancePct}," +
                        "${r.totalComments},${r.avgPerStream},${r.streak},${r.firstSeen},${r.lastSeen}\n")
                }
            })
        }
        share(ctx, arrayListOf(uri(ctx, f)), "Export regulars")
    }

    private fun share(ctx: Context, uris: ArrayList<Uri>, title: String) {
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/csv"*/
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
