package com.pureplay.player

data class Line(val ms: Long, val words: String)

private val timestamp = Regex("""\[(\d{1,4}):(\d{2})(?:[.:](\d{1,3}))?]""")

fun parseLrc(text: String): List<Line> = text.lineSequence().flatMap { row ->
    val words = row.replace(timestamp, "").trim()
    timestamp.findAll(row).map {
        val (m, s, fraction) = it.destructured
        Line(m.toLong() * 60000 + s.toLong() * 1000 + fraction.padEnd(3,'0').toLong(), words)
    }
}.sortedBy { it.ms }.toList()
