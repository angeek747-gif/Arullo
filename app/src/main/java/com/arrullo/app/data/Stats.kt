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
)

object Stats {
    fun summarize(date: LocalDate, events: List<EventEntity>, now: Long = System.currentTimeMillis()): DaySummary {
        var feeds = 0
        var breast = 0L
        var bottle = 0.0
        var pump = 0.0
        var wet = 0
        var dirty = 0
        var sleep = 0L
        var naps = 0
        for (e in events) {
            if (e.deleted) continue
            val d = Timers.json(e)
            when (EventType.of(e.type)) {
                EventType.BREAST -> { feeds++; breast += Timers.durationMs(e, now) }
                EventType.BOTTLE -> { feeds++; bottle += d.optDouble("ml", 0.0) }
                EventType.PUMP -> pump += d.optDouble("mlLeft", 0.0) + d.optDouble("mlRight", 0.0)
                EventType.DIAPER -> when (d.optString("kind")) {
                    Diaper.WET -> wet++
                    Diaper.DIRTY -> dirty++
                    Diaper.MIXED -> { wet++; dirty++ }
                }
                EventType.SLEEP -> {
                    sleep += Timers.durationMs(e, now)
                    if (d.optString("kind") != Sleep.NIGHT) naps++
                }
                else -> Unit
            }
        }
        return DaySummary(date, feeds, breast, bottle, pump, wet, dirty, sleep, naps)
    }
}
