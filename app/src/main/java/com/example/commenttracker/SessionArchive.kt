/*package com.example.commenttracker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object SessionArchive {
    data class Session(val label: String, val start: Long, val counts: Map<String, Int>)

    private fun file(ctx: Context) = File(ctx.filesDir, "session_archive.json")

    fun loadAll(ctx: Context): List<Session> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val c = o.getJSONObject("counts")
                val map = c.keys().asSequence().associateWith { c.getInt(it) }
                Session(o.getString("label"), o.getLong("start"), map)
            }.sortedBy { it.start }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, label: String, start: Long, comments: List<TimedComment>) {
        if (comments.isEmpty()) return
        val counts = comments.groupingBy { it.author }.eachCount()
        val all = loadAll(ctx).filterNot { it.start == start } + Session(label, start, counts)
        val arr = JSONArray()
        all.sortedBy { it.start }.forEach { s ->
            arr.put(JSONObject().apply {
                put("label", s.label)
                put("start", s.start)
                put("counts", JSONObject().apply { s.counts.forEach { (k, v) -> put(k, v) } })
            })
        }
        file(ctx).writeText(arr.toString())
    }
} */
