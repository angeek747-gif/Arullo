package com.arrullo.app.data

import kotlin.math.abs

/** Textos del resumen del día: los mismos en la tarjeta y al compartir. */
object DayShare {

    data class Line(val emoji: String, val title: String, val value: String, val delta: String?, val details: List<String>)

    fun lines(s: DaySummary, prev: DaySummary?, useOz: Boolean): List<Line> {
        val out = mutableListOf<Line>()
        out += Line("🍼", "Tomas", "${s.feeds}", prev?.let { count(s.feeds - it.feeds) }, listOfNotNull(
            listOfNotNull(
                if (s.breastFeeds > 0) "${s.breastFeeds} pecho (${Fmt.duration(s.breastMs)})" else null,
                if (s.bottleFeeds > 0) "${s.bottleFeeds} biberón (${Fmt.volume(s.bottleMl, useOz)})" else null,
            ).joinToString(" · ").ifBlank { null },
            if (s.avgGapMs > 0) "cada ${Fmt.duration(s.avgGapMs)} en promedio" else null,
        ))
        out += Line("🧷", "Pañales", "${s.diapers}", prev?.let { count(s.diapers - it.diapers) }, listOf(
            "${s.wet} pipí · ${s.dirty} popó" + if (s.mixed > 0) " (${s.mixed} ${if (s.mixed == 1) "mixto" else "mixtos"})" else "",
        ))
        out += Line("🌙", "Sueño", if (s.sleepMs > 0) Fmt.duration(s.sleepMs) else "—", prev?.let { time(s.sleepMs - it.sleepMs) }, listOfNotNull(
            if (s.longestSleepMs > 0) "tramo más largo: ${Fmt.duration(s.longestSleepMs)}" +
                if (s.longestSleepMs > s.sleepMs) " (empezó la noche anterior)" else "" else null,
        ))
        if (s.pumpMl > 0) out += Line("🫙", "Extracción", Fmt.volume(s.pumpMl, useOz), null, emptyList())
        s.lastTemp?.let { out += Line("🌡️", "Última temperatura", "%.1f °C".format(it), null, emptyList()) }
        if (s.medicines > 0) out += Line("💊", "Medicinas", "${s.medicines}", null, emptyList())
        return out
    }

    fun symbol(level: DayReading.Level): String = when (level) {
        DayReading.Level.ALERT -> "🔴"
        DayReading.Level.WARN -> "⚠️"
        DayReading.Level.INFO -> "ℹ️"
        DayReading.Level.OK -> "✅"
    }

    fun text(
        babyName: String, dayLabel: String, s: DaySummary, prev: DaySummary?, prevLabel: String,
        findings: List<DayReading.Finding>, useOz: Boolean,
    ): String = buildString {
        appendLine("$babyName · $dayLabel")
        for (l in lines(s, prev, useOz)) {
            append("${l.emoji} ${l.title}: ${l.value}")
            l.delta?.let { append(" ($it $prevLabel)") }
            appendLine()
            l.details.forEach { appendLine("   $it") }
        }
        if (findings.isNotEmpty()) {
            appendLine()
            appendLine("Lectura del día")
            findings.forEach { appendLine("${symbol(it.level)} ${it.text}") }
            append(DayReading.DISCLAIMER)
        }
    }.trim()

    private fun count(d: Int): String = if (d > 0) "+$d" else if (d < 0) "−${-d}" else "="

    private fun time(ms: Long): String =
        if (abs(ms) < 60_000L) "=" else (if (ms > 0) "+" else "−") + Fmt.duration(abs(ms))
}
