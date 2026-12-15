package com.arrullo.app.data

import com.arrullo.app.export.ReportMath
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * "Lectura del día": compara lo anotado con los rangos pediátricos habituales para la edad.
 * Es orientación informativa, no un diagnóstico, y nunca recomienda medicinas.
 *
 * Fuentes: CDC (tomas y pañales del recién nacido), AAP / healthychildren.org (fiebre, color del
 * popó, fórmula), OMS (temperatura en la axila) y AASM / NSF (horas de sueño).
 */
object DayReading {

    enum class Level { ALERT, WARN, INFO, OK }

    data class Finding(val level: Level, val text: String)

    const val DISCLAIMER = "Orientativo, según lo que anotaron. No sustituye al pediatra."
    const val ALWAYS = "Si lo notas muy dormido o decaído, no quiere comer o le cuesta respirar, busca atención " +
        "médica enseguida, aunque aquí no salga ningún aviso."

    private const val HOUR = 3600_000L
    const val DAY_MS = 24 * HOUR
    private const val MIN_RECORDS = 4
    private const val NEWBORN_DAYS = 28
    private const val SIX_WEEKS = 42

    /**
     * Lee lo ocurrido entre [from] y [to] (unas 24 h). [events] debe incluir al menos un día
     * anterior a [from]. [current] es true cuando la ventana termina ahora mismo.
     */
    fun read(birthDate: Long, events: List<EventEntity>, from: Long, to: Long, current: Boolean): List<Finding> {
        val birth = Fmt.toLocalDate(birthDate)
        val date = Fmt.toLocalDate(to - 1)
        if (date.isBefore(birth)) return emptyList()
        val live = events.filter { !it.deleted && it.startAt < to }
        val inside = live.filter { it.startAt >= from }
        val ageDays = ChronoUnit.DAYS.between(birth, date).toInt()

        val out = mutableListOf<Finding>()
        out += temperature(birth, inside, ageDays, current)
        out += stoolColor(birth, inside, current)
        out += counts(birth, date, live, inside, from, to, ageDays, current)
        return out.sortedBy { it.level.ordinal } // estable: conserva el orden dentro de cada nivel
    }

    // ---------- Temperatura ----------

    private fun temperature(birth: LocalDate, events: List<EventEntity>, ageDays: Int, current: Boolean): List<Finding> {
        val readings = events.filter { EventType.of(it.type) == EventType.TEMP }
            .map { it to Timers.json(it).optDouble("celsius", 0.0) }
            .filter { it.second > 0.0 }
        if (readings.isEmpty()) return emptyList()
        val out = mutableListOf<Finding>()
        val (hotEvent, hot) = readings.maxBy { it.second }
        val day = Fmt.toLocalDate(hotEvent.startAt)
        val at = "${deg(hot)} a las ${Fmt.time(hotEvent.startAt)}"
        val upTo3 = !day.isAfter(birth.plusMonths(3))
        val upTo6 = !day.isAfter(birth.plusMonths(6))
        when {
            upTo3 && hot >= 38.0 -> out += Finding(
                Level.ALERT,
                if (current) "Fiebre: $at. Hasta los 3 meses hay que llamar al pediatra o ir a emergencias de inmediato."
                else "Ese día hubo fiebre: $at. Hasta los 3 meses siempre se consulta de inmediato; si no lo hiciste, llama al pediatra.",
            )
            upTo3 && hot >= 37.5 -> out += Finding(
                Level.WARN,
                "Temperatura: $at. Si fue en la axila, a esta edad ya puede ser fiebre: " +
                    if (current) "vuelve a tomarla y llama al pediatra." else "coméntalo con el pediatra.",
            )
            !upTo3 && upTo6 && hot >= 38.3 -> out += Finding(Level.WARN, "Fiebre: $at. A esta edad conviene llamar al pediatra.")
            !upTo6 && hot >= 39.4 -> out += Finding(Level.WARN, "Fiebre alta: $at. Conviene llamar al pediatra.")
            hot >= 38.0 -> out += Finding(Level.INFO, "Fiebre: $at. Vigila cómo está y consulta si sube, dura o te preocupa.")
        }
        if (ageDays < NEWBORN_DAYS) {
            val (coldEvent, cold) = readings.minBy { it.second }
            val coldAt = "${deg(cold)} a las ${Fmt.time(coldEvent.startAt)}"
            if (cold < 35.5) out += Finding(
                Level.ALERT,
                "Temperatura muy baja: $coldAt. En un recién nacido es señal de alarma: " +
                    if (current) "abrígalo piel con piel y busca atención médica ya." else "si no lo consultaste, llama al pediatra.",
            )
            else if (cold < 36.5) out += Finding(
                Level.WARN,
                "Temperatura algo baja: $coldAt. " +
                    if (current) "Abrígalo piel con piel y repítela en una hora; si sigue baja, llama al pediatra."
                    else "Coméntalo con el pediatra si se repite.",
            )
        }
        if (out.isEmpty()) out += Finding(Level.OK, "Temperatura: ${deg(hot)}, sin fiebre.")
        return out
    }

    // ---------- Color del popó ----------

    private fun stoolColor(birth: LocalDate, events: List<EventEntity>, current: Boolean): List<Finding> =
        events.filter { EventType.of(it.type) == EventType.DIAPER }.mapNotNull { e ->
            val d = Timers.json(e)
            if (d.optString("kind") != Diaper.DIRTY && d.optString("kind") != Diaper.MIXED) return@mapNotNull null
            val color = d.optString("color")
            val age = ChronoUnit.DAYS.between(birth, Fmt.toLocalDate(e.startAt))
            color.takeIf { it == "Rojo" || it == "Blanco" || (it == "Negro" && age > 3) }
        }.distinct().map { color ->
            Finding(
                Level.ALERT,
                "Popó de color ${color.lowercase()}: este color siempre se consulta. " +
                    if (current) "Llama hoy al pediatra y, si puedes, guarda una foto." else "Si no lo hiciste, llama al pediatra.",
            )
        }

    // ---------- Cantidades ----------

    private fun counts(
        birth: LocalDate, date: LocalDate, live: List<EventEntity>, inside: List<EventEntity>,
        from: Long, to: Long, ageDays: Int, current: Boolean,
    ): List<Finding> {
        val countable = setOf(EventType.BREAST, EventType.BOTTLE, EventType.DIAPER)
        val candidates = inside.filter { EventType.of(it.type) in countable }
        val duplicates = ReportMath.likelyDuplicates(candidates.map { ReportMath.Item(it.id, it.type, it.startAt) })
        val s = Stats.summarize(date, live.filter { it.id !in duplicates }, to, from, to)
        val span = if (current) "en 24 h" else "ese día"

        val first = live.minOfOrNull { it.startAt }
        if (first == null || first > from + 3 * HOUR || ageDays < 1) {
            return listOf(Finding(Level.INFO, "Faltan datos: todavía no hay 24 h de registros para comparar."))
        }
        val records = s.feeds + s.diapers
        if (records < MIN_RECORDS) {
            val young = ageDays < 365
            return listOf(
                Finding(
                    if (young) Level.WARN else Level.INFO,
                    "Faltan datos: entre tomas y pañales solo hay $records ${plural(records, "registro", "registros")} $span. " +
                        if (young) "Si no faltó anotar y de verdad fue tan poco, llama al pediatra." else "Así no se puede comparar.",
                ),
            )
        }

        val out = mutableListOf<Finding>()
        out += feeds(s, ageDays, span)
        out += wet(s, ageDays, span)
        val breastMilk = s.breastFeeds > 0 || inside.any {
            EventType.of(it.type) == EventType.BOTTLE && Timers.json(it).optString("content") == "breastmilk"
        }
        out += dirty(s, ageDays, span, breastMilk)
        sleep(s, birth, date)?.let { out += it }
        if (duplicates.isNotEmpty()) {
            val n = duplicates.size
            out += Finding(
                Level.INFO,
                "Hay $n ${plural(n, "posible registro duplicado", "posibles registros duplicados")} (a menos de 2 min de otro igual). " +
                    "Aquí no se ${plural(n, "cuenta", "cuentan")}; si sobra, bórralo en Día a día.",
            )
        }
        return out
    }

    private fun feeds(s: DaySummary, ageDays: Int, span: String): Finding {
        val n = "Tomas: ${s.feeds} $span"
        if (s.feeds == 0) return Finding(Level.WARN, "No hay tomas anotadas $span. $MISSED")
        if (ageDays >= NEWBORN_DAYS) return Finding(Level.INFO, "$n. A esta edad el ritmo varía de un bebé a otro.")
        val formulaOnly = s.breastFeeds == 0
        val min = if (formulaOnly && ageDays >= 21) 6 else 8
        return when {
            s.feeds < min -> Finding(Level.WARN, "$n; lo habitual a esta edad son $min o más. $MISSED")
            s.feeds > 12 -> Finding(Level.INFO, "$n, por encima de las 8 a 12 habituales. Si se queda con hambre, coméntalo con el pediatra.")
            else -> Finding(Level.OK, "$n, dentro de lo esperado ($min a 12).")
        }
    }

    private fun wet(s: DaySummary, ageDays: Int, span: String): Finding {
        val n = "Pipí: ${s.wet} ${plural(s.wet, "pañal", "pañales")} $span"
        if (s.wet == 0) return Finding(Level.WARN, "No hay pañales de pipí anotados $span. $MISSED")
        // La ventana abarca dos días de vida: se usa el mínimo del más joven.
        val min = listOf(1, 2, 5).getOrElse(ageDays - 1) { 6 }
        return when {
            ageDays >= SIX_WEEKS -> Finding(Level.INFO, "$n.")
            s.wet < min -> Finding(Level.WARN, "$n; lo esperado a esta edad son $min o más. $MISSED")
            else -> Finding(Level.OK, "$n, dentro de lo esperado ($min o más).")
        }
    }

    private fun dirty(s: DaySummary, ageDays: Int, span: String, breastMilk: Boolean): Finding {
        val n = "Popó: ${s.dirty} $span"
        val min = if (ageDays <= 1) 1 else 3
        return when {
            ageDays >= SIX_WEEKS || !breastMilk -> Finding(Level.INFO, "$n. La frecuencia varía mucho de un bebé a otro.")
            s.dirty < min -> Finding(Level.WARN, "$n; con leche materna lo habitual a esta edad es $min o más. $MISSED")
            else -> Finding(Level.OK, "$n, dentro de lo esperado ($min o más).")
        }
    }

    private fun sleep(s: DaySummary, birth: LocalDate, date: LocalDate): Finding? {
        if (s.sleepMs <= 0L) return null
        val (min, max) = when {
            date.isBefore(birth.plusMonths(4)) -> 14 to 17
            date.isBefore(birth.plusYears(1)) -> 12 to 16
            else -> 11 to 14
        }
        val n = "Sueño: ${Fmt.duration(s.sleepMs)}"
        return when {
            s.sleepMs < min * HOUR -> Finding(Level.INFO, "$n, menos de las $min a $max h habituales. Varía mucho, y es fácil que falte anotar alguno.")
            s.sleepMs > max * HOUR -> Finding(Level.INFO, "$n, más de las $min a $max h habituales. Si cuesta despertarlo para comer, llama al pediatra.")
            else -> Finding(Level.OK, "$n, dentro de lo habitual ($min a $max h).")
        }
    }

    private const val MISSED = "¿Faltó anotar alguno? Si no, consulta al pediatra."

    private fun deg(c: Double) = "%.1f °C".format(c)
    private fun plural(n: Int, one: String, many: String) = if (n == 1) one else many
}
