package com.arrullo.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object Fmt {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val es = Locale("es")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", es)
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", es)
    private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", es)

    fun toLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    fun toLocalDateTime(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
    fun startOfDay(millis: Long): Long = startOfDay(toLocalDate(millis))

    fun time(millis: Long): String = toLocalDateTime(millis).format(timeFmt)
    fun day(date: LocalDate): String = date.format(dayFmt).replaceFirstChar { it.uppercase() }
    fun date(millis: Long): String = toLocalDate(millis).format(dateFmt)

    /** "1 h 05 min", "12 min", "45 s". */
    fun duration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        return when {
            h > 0 -> "$h h ${"%02d".format(m)} min"
            m > 0 -> "$m min"
            else -> "${totalSec} s"
        }
    }

    /** Reloj "1:05:09" o "05:09" para cronómetros. */
    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    fun ago(millis: Long, now: Long = System.currentTimeMillis()): String {
        val diff = now - millis
        return if (diff < 60_000) "justo ahora" else "hace ${duration(diff)}"
    }

    fun volume(ml: Double, useOz: Boolean): String =
        if (useOz) "%.1f oz".format(ml / 29.5735) else "${ml.roundToInt()} ml"

    /** Volumen en ambas unidades, la preferida primero: "90 ml · 3,0 oz". */
    fun volumeBoth(ml: Double, useOz: Boolean): String =
        "${volume(ml, useOz)} · ${volume(ml, !useOz)}"

    fun age(birth: Long, at: Long = System.currentTimeMillis()): String {
        val b = toLocalDate(birth)
        val now = toLocalDate(at)
        if (now.isBefore(b)) return "aún no ha nacido"
        val p = Period.between(b, now)
        val days = java.time.temporal.ChronoUnit.DAYS.between(b, now)
        return when {
            days < 14 -> if (days == 1L) "1 día" else "$days días"
            days < 60 -> "${days / 7} semanas"
            p.years < 1 -> "${p.months} meses" + if (p.days > 0) " ${p.days} d" else ""
            else -> "${p.years} año${if (p.years > 1) "s" else ""}" + if (p.months > 0) " ${p.months} m" else ""
        }
    }

    /** Edad en meses con decimales (para las curvas OMS). */
    fun ageMonths(birth: Long, at: Long): Double = (at - birth) / (1000.0 * 60 * 60 * 24 * 30.4375)
}

/** Texto corto que resume un evento para la línea de tiempo y el PDF. */
fun EventEntity.describe(useOz: Boolean, now: Long = System.currentTimeMillis()): String {
    val t = EventType.of(type)
    val d = Timers.json(this)
    val parts = mutableListOf<String>()
    when (t) {
        EventType.BREAST -> {
            val (l, r) = Timers.breastElapsed(d, now)
            if (l > 0) parts += "Izq ${Fmt.duration(l)}"
            if (r > 0) parts += "Der ${Fmt.duration(r)}"
            if (endAt == null) parts += if (Timers.isRunning(d)) "en curso" else "en pausa"
        }
        EventType.BOTTLE -> {
            parts += Fmt.volumeBoth(d.optDouble("ml", 0.0), useOz)
            Bottle.contents[d.optString("content")]?.let { parts += it.lowercase() }
        }
        EventType.PUMP -> {
            val l = d.optDouble("mlLeft", 0.0)
            val r = d.optDouble("mlRight", 0.0)
            if (l + r > 0) parts += Fmt.volumeBoth(l + r, useOz)
            parts += Fmt.duration(Timers.durationMs(this, now))
            if (endAt == null) parts += "en curso"
        }
        EventType.SLEEP -> {
            parts += if (d.optString("kind") == Sleep.NIGHT) "Noche" else "Siesta"
            parts += Fmt.duration(Timers.durationMs(this, now))
            if (endAt == null) parts += "durmiendo"
        }
        EventType.DIAPER -> {
            Diaper.labels[d.optString("kind")]?.let { parts += it }
            d.optString("color").takeIf { it.isNotBlank() }?.let { parts += it.lowercase() }
            d.optString("texture").takeIf { it.isNotBlank() }?.let { parts += it.lowercase() }
        }
        EventType.SOLIDS -> {
            d.optString("food").takeIf { it.isNotBlank() }?.let { parts += it }
            d.optString("amount").takeIf { it.isNotBlank() }?.let { parts += it }
            d.optString("reaction").takeIf { it.isNotBlank() }?.let { parts += it.lowercase() }
        }
        EventType.TEMP -> parts += "%.1f °C".format(d.optDouble("celsius", 0.0))
        EventType.MEDICINE, EventType.VACCINE -> {
            d.optString("name").takeIf { it.isNotBlank() }?.let { parts += it }
            d.optString("dose").takeIf { it.isNotBlank() }?.let { parts += it }
        }
        EventType.ACTIVITY -> {
            d.optString("kind").takeIf { it.isNotBlank() }?.let { parts += it }
            val min = d.optInt("minutes", 0)
            if (min > 0) parts += "$min min"
        }
        EventType.NOTE -> Unit
    }
    if (note.isNotBlank()) parts += "“$note”"
    return parts.joinToString(" · ")
}
