package com.arrullo.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

internal object TestEvents {
    init { TimeZone.setDefault(TimeZone.getTimeZone("America/Caracas")) }

    val birth: LocalDate = LocalDate.of(2026, 3, 1)
    val birthMs = at(birth, 12)
    private var n = 0

    fun at(d: LocalDate, h: Int, m: Int = 0): Long =
        LocalDateTime.of(d, java.time.LocalTime.of(h, m)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun ev(type: EventType, start: Long, data: String = "{}", end: Long? = start) =
        EventEntity("e${n++}", "f", "b", type.name, start, end, data, updatedAt = start)

    fun breast(t: Long) = ev(EventType.BREAST, t, """{"leftMs":600000,"rightMs":0,"runningSince":0}""", t + 600_000)
    fun bottle(t: Long, ml: Int = 60, content: String = "formula") = ev(EventType.BOTTLE, t, """{"ml":$ml,"content":"$content"}""")
    fun diaper(t: Long, kind: String, color: String? = null) =
        ev(EventType.DIAPER, t, if (color == null) """{"kind":"$kind"}""" else """{"kind":"$kind","color":"$color"}""")
    fun sleep(a: Long, b: Long?, data: String = """{"kind":"night"}""") = ev(EventType.SLEEP, a, data, b)
    fun temp(t: Long, c: Double) = ev(EventType.TEMP, t, """{"celsius":$c}""")

    /** Un día normal de recién nacido: 9 tomas, 6 pipí, 3 popó. */
    fun normalDay(d: LocalDate): List<EventEntity> =
        (0 until 9).map { breast(at(d, it * 2 + 2)) } +
            (0 until 3).map { diaper(at(d, it * 5 + 3), Diaper.WET) } +
            (0 until 3).map { diaper(at(d, it * 5 + 5), Diaper.MIXED) }
}
