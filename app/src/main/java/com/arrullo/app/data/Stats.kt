package com.arrullo.app.data

import java.time.LocalDate

data class DaySummary(
    val date: LocalDate,
    val feeds: Int,
    val breastMs: Long,
    val bottleMl: Double,
    val pumpMl: Double,
    val wet: Int,
    val dirty: Int,
    val sleepMs: Long,
    val napCount: Int,
    val breastFeeds: Int = 0,
    val bottleFeeds: Int = 0,
    val mixed: Int = 0,
    val longestSleepMs: Long = 0L,
    val avgGapMs: Long = 0L,
    val lastTemp: Double? = null,
    val medicines: Int = 0,
) {
    /** Pañales usados: un mixto cuenta una sola vez. */
    val diapers: Int get() = wet + dirty - mixed
    val isEmpty: Boolean
        get() = feeds == 0 && diapers == 0 && sleepMs == 0L && pumpMl == 0.0 && lastTemp == null && medicines == 0
}

object Stats {
    private val VALID_GAP = 15 * 60_000L..12 * 3600_000L

    /**
     * Resume lo ocurrido entre [from] y [to] (por defecto, el día [date] completo).
     *
     * Cada registro cuenta en el momento en que empezó, salvo el sueño, que se reparte:
     * de un sueño de 22:00 a 02:00, 2 h van a un día y 2 h al siguiente. Para eso [events]
     * debe incluir también los registros del día anterior.
     */
    fun summarize(
        date: LocalDate,
        events: List<EventEntity>,
        now: Long = System.currentTimeMillis(),
        from: Long = Fmt.startOfDay(date),
        to: Long = Fmt.startOfDay(date.plusDays(1)),
    ): DaySummary {
        var breastFeeds = 0
        var bottleFeeds = 0
        var breast = 0L
        var bottle = 0.0
        var pump = 0.0
        var wet = 0
        var dirty = 0
        var mixed = 0
        var sleep = 0L
        var longest = 0L
        var naps = 0
        var medicines = 0
        var lastTemp: Pair<Long, Double>? = null
        val feedTimes = mutableListOf<Long>()
        for (e in events) {
            if (e.deleted) continue
            val type = EventType.of(e.type)
            val d = Timers.json(e)
            if (type == EventType.SLEEP) {
                val part = sleepWithin(e, from, to, now)
                if (part > 0L) {
                    sleep += part
                    longest = maxOf(longest, sleepWithin(e, Long.MIN_VALUE, to, now))
                }
                if (e.startAt in from until to && d.optString("kind") != Sleep.NIGHT) naps++
                continue
            }
            if (e.startAt !in from until to) continue
            when (type) {
                EventType.BREAST -> { breastFeeds++; breast += Timers.durationMs(e, now); feedTimes += e.startAt }
                EventType.BOTTLE -> { bottleFeeds++; bottle += d.optDouble("ml", 0.0); feedTimes += e.startAt }
                EventType.PUMP -> pump += d.optDouble("mlLeft", 0.0) + d.optDouble("mlRight", 0.0)
                EventType.DIAPER -> when (d.optString("kind")) {
                    Diaper.WET -> wet++
                    Diaper.DIRTY -> dirty++
                    Diaper.MIXED -> { wet++; dirty++; mixed++ }
                }
                EventType.TEMP -> {
                    val c = d.optDouble("celsius", 0.0)
                    if (c > 0.0 && e.startAt >= (lastTemp?.first ?: Long.MIN_VALUE)) lastTemp = e.startAt to c
                }
                EventType.MEDICINE -> medicines++
                else -> Unit
            }
        }
        val gaps = feedTimes.sorted().zipWithNext { a, b -> b - a }.filter { it in VALID_GAP }
        return DaySummary(
            date = date, feeds = breastFeeds + bottleFeeds, breastMs = breast, bottleMl = bottle, pumpMl = pump,
            wet = wet, dirty = dirty, sleepMs = sleep, napCount = naps,
            breastFeeds = breastFeeds, bottleFeeds = bottleFeeds, mixed = mixed, longestSleepMs = longest,
            avgGapMs = if (gaps.isEmpty()) 0L else gaps.average().toLong(),
            lastTemp = lastTemp?.second, medicines = medicines,
        )
    }

    /** Parte del sueño [e] que cae entre [from] y [to]. Si hubo pausas, se descuentan en proporción. */
    fun sleepWithin(e: EventEntity, from: Long, to: Long, now: Long): Long {
        val end = e.endAt ?: now
        val span = end - e.startAt
        if (span <= 0L) return 0L
        val overlap = minOf(end, to) - maxOf(e.startAt, from)
        if (overlap <= 0L) return 0L
        val slept = Timers.durationMs(e, now).coerceIn(0L, span)
        return (overlap.toDouble() * slept / span).toLong()
    }

    /** Registros que se muestran en [day]: los que empezaron ese día y el sueño que viene de la noche anterior. */
    fun touching(events: List<EventEntity>, day: LocalDate, now: Long): List<EventEntity> {
        val from = Fmt.startOfDay(day)
        val to = Fmt.startOfDay(day.plusDays(1))
        return events.filter {
            it.startAt in from until to ||
                (EventType.of(it.type) == EventType.SLEEP && sleepWithin(it, from, to, now) > 0L)
        }
    }

    /**
     * Con qué comparar [day]: si es hoy, con ayer hasta esta misma hora; si ya pasó, con el
     * día anterior completo. Devuelve null si ese periodo no tiene registros.
     */
    fun previous(day: LocalDate, events: List<EventEntity>, now: Long): DaySummary? {
        val prev = day.minusDays(1)
        val from = Fmt.startOfDay(prev)
        val end = Fmt.startOfDay(day)
        val to = if (day == Fmt.toLocalDate(now)) minOf(end, from + (now - end)) else end
        return summarize(prev, events, now, from, to).takeUnless { it.isEmpty }
    }
}
