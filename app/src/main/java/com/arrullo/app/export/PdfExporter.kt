package com.arrullo.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.arrullo.app.container
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.GrowthEntity
import com.arrullo.app.data.Stats
import com.arrullo.app.data.describe
import com.arrullo.app.growth.Indicator
import com.arrullo.app.growth.WhoGrowth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

/** Informe limpio en PDF (A4) para llevar al pediatra. */
object PdfExporter {

    private const val W = 595
    private const val H = 842
    private const val M = 40f

    private val cTitle = Color.parseColor("#C8664F")
    private val cText = Color.parseColor("#4A3B36")
    private val cMuted = Color.parseColor("#8A7A72")
    private val cLine = Color.parseColor("#EADBD0")

    private fun paint(size: Float, bold: Boolean = false, color: Int = cText) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private class Writer(private val doc: PdfDocument) {
        private var pageNo = 0
        private var page: PdfDocument.Page? = null
        lateinit var canvas: Canvas
        var y = 0f

        init { newPage() }

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            page = p
            canvas = p.canvas
            y = M
            canvas.drawText("Arrullo · página $pageNo", M, H - 20f, PdfExporter.paint(8f, color = PdfExporter.cMuted))
        }

        fun ensure(space: Float) { if (y + space > H - 40f) newPage() }

        fun text(t: String, p: Paint, x: Float = M, gap: Float = 4f) {
            ensure(p.textSize + gap)
            y += p.textSize
            canvas.drawText(t, x, y, p)
            y += gap
        }

        fun row(cells: List<String>, xs: List<Float>, p: Paint, line: Boolean = true) {
            ensure(p.textSize + 8f)
            y += p.textSize
            cells.forEachIndexed { i, c -> canvas.drawText(c, xs[i], y, p) }
            y += 5f
            if (line) canvas.drawLine(M, y, W - M, y, Paint().apply { color = PdfExporter.cLine; strokeWidth = 0.6f })
            y += 3f
        }

        fun finish() { page?.let { doc.finishPage(it) }; page = null }
    }

    suspend fun export(context: Context, baby: BabyEntity, days: Int, useOz: Boolean): File = withContext(Dispatchers.IO) {
        val repo = context.container.repo
        val who = context.container.who
        val today = LocalDate.now()
        val requestedFrom = today.minusDays(days - 1L)
        val allEvents = repo.listEvents(baby.id, Fmt.startOfDay(requestedFrom), Fmt.startOfDay(today.plusDays(1)))
            .filter { !it.deleted }
        // Sueño de la noche anterior al informe: puede terminar dentro del primer día.
        val nightBefore = repo.listEvents(baby.id, Fmt.startOfDay(requestedFrom.minusDays(1)), Fmt.startOfDay(requestedFrom))
            .filter { !it.deleted && EventType.of(it.type) == EventType.SLEEP }
        // El informe empieza al nacer o en el primer registro, no antes.
        val fromDate = ReportMath.reportStart(
            requestedFrom = requestedFrom,
            birthDay = Fmt.toLocalDate(baby.birthDate),
            firstEventDay = allEvents.minOfOrNull { it.startAt }?.let { Fmt.toLocalDate(it) },
            today = today,
        )
        val events = allEvents.filter { it.startAt >= Fmt.startOfDay(fromDate) }
        val shownDays = (java.time.temporal.ChronoUnit.DAYS.between(fromDate, today) + 1).toInt()
        val growth = repo.growthList(baby.id)

        val dupTypes = setOf(EventType.BREAST, EventType.BOTTLE, EventType.DIAPER)
        val duplicateIds = ReportMath.likelyDuplicates(
            events.filter { EventType.of(it.type) in dupTypes }
                .map { ReportMath.Item(it.id, it.type, it.startAt) }
        )

        val doc = PdfDocument()
        val w = Writer(doc)
        val h1 = paint(20f, bold = true, color = cTitle)
        val h2 = paint(13f, bold = true)
        val body = paint(10f)
        val bold = paint(10f, bold = true)
        val small = paint(9f, color = cMuted)

        w.text("Resumen para el pediatra", h1, gap = 6f)
        w.text("${baby.name} · ${if (baby.sex == "M") "niño" else "niña"} · nació el ${Fmt.date(baby.birthDate)} · ${Fmt.age(baby.birthDate)}", body)
        w.text("Periodo: ${Fmt.day(fromDate)} – ${Fmt.day(today)} ($shownDays ${if (shownDays == 1) "día" else "días"})", small, gap = 12f)

        val eventsByDay = (0 until shownDays).associate { i ->
            val d = fromDate.plusDays(i.toLong())
            val start = Fmt.startOfDay(d)
            val end = Fmt.startOfDay(d.plusDays(1))
            d to events.filter { it.startAt in start until end }
        }
        val byDay = eventsByDay.keys.map { d -> Stats.summarize(d, nightBefore + allEvents) }

        // Promedios: solo días completos con registros (hoy está en curso).
        val avgDays = ReportMath.daysForAverages(eventsByDay.filterValues { it.isNotEmpty() }.keys.toList(), today).toSet()
        val avgRows = byDay.filter { it.date in avgDays }
        val n = avgRows.size
        if (n == 0) {
            w.text("Promedios por día", h2, gap = 6f)
            w.text("Aún no hay registros suficientes para calcular promedios.", body, gap = 12f)
        } else {
            val basis = when {
                avgDays.singleOrNull() == today -> "solo hoy, día en curso"
                n == 1 -> "1 día completo con registros"
                else -> "$n días completos con registros"
            }
            w.text("Promedios por día ($basis)", h2, gap = 6f)
            w.text("Tomas: %.1f  ·  Pecho: %d min  ·  Biberón: %s".format(
                avgRows.sumOf { it.feeds } / n.toDouble(),
                (avgRows.sumOf { it.breastMs } / n / 60000),
                Fmt.volume(avgRows.sumOf { it.bottleMl } / n, useOz),
            ), body)
            w.text("Pañales: %.1f pipí · %.1f popó  ·  Sueño: %s".format(
                avgRows.sumOf { it.wet } / n.toDouble(),
                avgRows.sumOf { it.dirty } / n.toDouble(),
                Fmt.duration(avgRows.sumOf { it.sleepMs } / n),
            ), body, gap = 12f)
        }

        // Tabla diaria
        w.text("Día a día", h2, gap = 6f)
        val xs = listOf(M, M + 110f, M + 160f, M + 225f, M + 305f, M + 400f)
        w.row(listOf("Fecha", "Tomas", "Pecho", "Biberón", "Pañales", "Sueño"), xs, bold)
        byDay.forEach { s ->
            val label = Fmt.day(s.date) + if (s.date == today) " (hoy)" else ""
            if (eventsByDay[s.date].isNullOrEmpty()) {
                w.row(listOf(label, "—", "—", "—", "—", "—"), xs, body)
            } else {
                w.row(listOf(
                    label, s.feeds.toString(), "${s.breastMs / 60000} min",
                    Fmt.volume(s.bottleMl, useOz), "${s.wet} / ${s.dirty}", Fmt.duration(s.sleepMs),
                ), xs, body)
            }
        }
        w.text("Pañales: pipí / popó (un pañal mixto cuenta en ambos). — = sin registros.", small)
        w.text("(hoy) = día en curso: se muestra, pero no entra en los promedios.", small, gap = 12f)

        // Posibles duplicados: mismo tipo con menos de 2 min de diferencia.
        if (duplicateIds.isNotEmpty()) {
            w.text("Revisar: posibles registros duplicados", h2, gap = 6f)
            events.filter { it.id in duplicateIds }
                .groupBy { Fmt.toLocalDate(it.startAt) }
                .toSortedMap()
                .forEach { (d, list) ->
                    val detail = list.groupingBy { EventType.of(it.type).label.lowercase() }.eachCount()
                        .entries.joinToString(", ") { "${it.value} de ${it.key}" }
                    w.text("${Fmt.day(d)}: $detail", body)
                }
            w.text("Registros del mismo tipo a menos de 2 min de otro. Si son repetidos, bórralos en Arrullo y vuelve a exportar.", small, gap = 12f)
        }

        // Crecimiento
        if (growth.isEmpty()) {
            w.text("Crecimiento", h2, gap = 6f)
            w.text("Sin mediciones de peso, talla ni perímetro cefálico. Añádelas en Arrullo para incluirlas aquí.", body, gap = 12f)
        } else {
            w.text("Crecimiento (percentiles OMS)", h2, gap = 6f)
            val gx = listOf(M, M + 95f, M + 165f, M + 285f, M + 400f)
            w.row(listOf("Fecha", "Edad", "Peso", "Talla", "Perímetro cefálico"), gx, bold)
            growth.forEach { g ->
                val months = Fmt.ageMonths(baby.birthDate, g.date)
                fun cell(v: Double?, ind: Indicator): String = v?.let {
                    val p = who.percentile(ind, baby.sex, months, it)
                    "%.2f %s".format(it, ind.unit) + (p?.let { pc -> " (P${pc.roundToInt()})" } ?: "")
                } ?: "—"
                w.row(listOf(Fmt.date(g.date), Fmt.age(baby.birthDate, g.date),
                    cell(g.weightKg, Indicator.WEIGHT), cell(g.lengthCm, Indicator.LENGTH), cell(g.headCm, Indicator.HEAD)), gx, body)
            }
            if (growth.any { it.weightKg != null }) drawWeightChart(w, who, baby, growth)
        }

        // Salud
        val health = events.filter { EventType.of(it.type) in setOf(EventType.TEMP, EventType.MEDICINE, EventType.VACCINE) }
        if (health.isNotEmpty()) {
            w.text("Temperatura, medicinas y vacunas", h2, gap = 6f)
            health.forEach { e ->
                w.text("${Fmt.date(e.startAt)} ${Fmt.time(e.startAt)} · ${EventType.of(e.type).label}: ${e.describe(useOz)}", body)
            }
            w.y += 8f
        }

        val notes = events.filter { it.note.isNotBlank() && EventType.of(it.type) == EventType.NOTE }
        if (notes.isNotEmpty()) {
            w.text("Notas de la familia", h2, gap = 6f)
            notes.forEach { e -> w.text("${Fmt.date(e.startAt)} · ${e.note.take(100)}", body) }
            w.y += 8f
        }

        w.text("Registro hecho por la familia con Arrullo. No sustituye la valoración médica.", small)
        w.finish()

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safe = baby.name.replace(Regex("[^\\p{L}\\p{N}]+"), "_")
        val file = File(dir, "Arrullo_${safe}_$today.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        file
    }

    private fun drawWeightChart(w: Writer, who: WhoGrowth, baby: BabyEntity, growth: List<GrowthEntity>) {
        val chartH = 190f
        w.ensure(chartH + 30f)
        w.y += 10f
        val left = M + 30f
        val top = w.y
        val right = W - M - 30f
        val bottom = top + chartH
        val maxMonth = (growth.maxOf { Fmt.ageMonths(baby.birthDate, it.date) } + 2).coerceIn(6.0, 36.0)
        val maxKg = (who.valueAt(Indicator.WEIGHT, baby.sex, maxMonth, 1.881) ?: 15.0) + 0.5
        val minKg = 2.0
        fun px(m: Double) = (left + (m / maxMonth) * (right - left)).toFloat()
        fun py(kg: Double) = (bottom - ((kg - minKg) / (maxKg - minKg)) * (bottom - top)).toFloat()

        val c = w.canvas
        val grid = Paint().apply { color = cLine; strokeWidth = 0.5f }
        val axis = paint(8f, color = cMuted)
        c.drawText("Peso para la edad (kg) · OMS", left, top - 2f, paint(9f, bold = true))
        for (m in 0..maxMonth.toInt() step (if (maxMonth > 12) 3 else 1)) {
            c.drawLine(px(m.toDouble()), top, px(m.toDouble()), bottom, grid)
            c.drawText("${m}m", px(m.toDouble()) - 6f, bottom + 10f, axis)
        }
        var kg = minKg.toInt()
        while (kg <= maxKg) {
            c.drawLine(left, py(kg.toDouble()), right, py(kg.toDouble()), grid)
            c.drawText("$kg", left - 16f, py(kg.toDouble()) + 3f, axis)
            kg += 2
        }
        WhoGrowth.CURVES.forEach { (label, z) ->
            val path = Path()
            var started = false
            var m = 0.0
            while (m <= maxMonth) {
                val v = who.valueAt(Indicator.WEIGHT, baby.sex, m, z) ?: break
                if (!started) { path.moveTo(px(m), py(v)); started = true } else path.lineTo(px(m), py(v))
                m += 0.25
            }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (z == 0.0) 1.4f else 0.8f
                color = if (z == 0.0) Color.parseColor("#8FB9A8") else Color.parseColor("#C9DDD4")
            }
            c.drawPath(path, stroke)
            who.valueAt(Indicator.WEIGHT, baby.sex, maxMonth, z)?.let { c.drawText(label, right + 3f, py(it) + 3f, axis) }
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cTitle }
        growth.filter { it.weightKg != null }.forEach { g ->
            c.drawCircle(px(Fmt.ageMonths(baby.birthDate, g.date)), py(g.weightKg!!), 3f, dot)
        }
        w.y = bottom + 22f
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Compartir resumen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
