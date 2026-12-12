package com.arrullo.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Stats
import com.arrullo.app.data.Timers
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.ScreenScaffold
import com.arrullo.app.ui.components.EditEventDialog
import com.arrullo.app.ui.components.EmptyHint
import com.arrullo.app.ui.components.EventRow
import com.arrullo.app.ui.components.InfoCard
import com.arrullo.app.ui.components.SectionTitle
import com.arrullo.app.ui.components.rememberNow
import java.time.LocalDate

@Composable
fun TimelineScreen(vm: AppViewModel, onStats: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val b = baby ?: return
    val useOz = settings?.useOz ?: false
    val now by rememberNow(30_000L)
    var day by remember { mutableStateOf(LocalDate.now()) }
    val events by remember(b.id, day) { vm.repo.eventsForDay(b.id, day) }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<EventEntity?>(null) }
    val summary = Stats.summarize(day, events, now)

    ScreenScaffold(
        "Día a día",
        actions = { IconButton(onClick = onStats) { Icon(Icons.Rounded.BarChart, contentDescription = "Patrones") } },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { day = day.minusDays(1) }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Día anterior") }
            Text(
                if (day == LocalDate.now()) "Hoy" else Fmt.day(day),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { day = day.plusDays(1) }, enabled = day.isBefore(LocalDate.now())) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Día siguiente")
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            item {
                DayBar(events, day, now)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                    InfoCard("Tomas", "${summary.feeds}", Modifier.weight(1f),
                        sub = if (summary.bottleMl > 0) Fmt.volume(summary.bottleMl, useOz) else "${summary.breastMs / 60000} min pecho")
                    InfoCard("Pañales", "${summary.wet + summary.dirty}", Modifier.weight(1f), sub = "${summary.wet} pipí · ${summary.dirty} popó")
                    InfoCard("Sueño", Fmt.duration(summary.sleepMs), Modifier.weight(1f), sub = "${summary.napCount} siestas")
                }
                SectionTitle("Registros")
            }
            if (events.isEmpty()) item { EmptyHint("Sin registros este día.") }
            items(events, key = { it.id }) { e ->
                EventRow(e, useOz, now) { editing = e }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    editing?.let { e ->
        EditEventDialog(
            e,
            onDismiss = { editing = null },
            onSave = { vm.act("Cambios guardados") { updateEvent(it) }; editing = null },
            onDelete = { vm.act("Registro borrado") { deleteEvent(it) }; editing = null },
        )
    }
}

/** Barra de 24 h: bloques de sueño, marcas de tomas y puntos de pañal. */
@Composable
fun DayBar(events: List<EventEntity>, day: LocalDate, now: Long) {
    val dayStart = Fmt.startOfDay(day)
    val dayMs = 24 * 3600_000f
    val colors = MaterialTheme.colorScheme
    val sleepColor = colors.secondary
    val feedColor = colors.primary
    val diaperColor = colors.tertiary
    Column {
        Canvas(Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp)) {
            val w = size.width
            val h = size.height
            drawRoundRect(colors.surfaceContainerHigh, size = Size(w, h), cornerRadius = CornerRadius(16f, 16f))
            for (hr in listOf(6, 12, 18)) {
                val x = w * hr / 24f
                drawLine(colors.outlineVariant, Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
            }
            for (e in events) {
                val type = EventType.of(e.type)
                val x0 = ((e.startAt - dayStart) / dayMs).coerceIn(0f, 1f) * w
                when (type) {
                    EventType.SLEEP -> {
                        val end = e.endAt ?: now
                        val x1 = ((end - dayStart) / dayMs).coerceIn(0f, 1f) * w
                        drawRoundRect(sleepColor.copy(alpha = 0.7f), Offset(x0, h * 0.15f), Size((x1 - x0).coerceAtLeast(4f), h * 0.4f), CornerRadius(8f, 8f))
                    }
                    EventType.BREAST, EventType.BOTTLE -> {
                        val dur = if (type == EventType.BREAST) Timers.durationMs(e, now) else 0L
                        val x1 = x0 + (dur / dayMs) * w
                        drawRoundRect(feedColor, Offset(x0, h * 0.6f), Size((x1 - x0).coerceAtLeast(6f), h * 0.25f), CornerRadius(6f, 6f))
                    }
                    EventType.DIAPER -> drawCircle(diaperColor, radius = 6f, center = Offset(x0, h * 0.08f + 4f))
                    else -> drawCircle(Color.Gray.copy(alpha = 0.5f), radius = 4f, center = Offset(x0, h * 0.92f))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("0h", "6h", "12h", "18h", "24h").forEachIndexed { i, label ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text(
            "▬ sueño   ▬ tomas   ● pañales",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
fun StatsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val b = baby ?: return
    val useOz = settings?.useOz ?: false
    val today = LocalDate.now()
    val from = today.minusDays(6)
    val events by remember(b.id) {
        vm.repo.eventsBetween(b.id, Fmt.startOfDay(from), Fmt.startOfDay(today.plusDays(1)))
    }.collectAsState(initial = emptyList())
    val days = (0..6).map { from.plusDays(it.toLong()) }
    val summaries = days.map { d ->
        val s = Fmt.startOfDay(d)
        val e = Fmt.startOfDay(d.plusDays(1))
        Stats.summarize(d, events.filter { it.startAt in s until e })
    }
    val labels = days.map { Fmt.day(it).take(3) }
    val feeds = events.filter { it.type in EventType.FEEDS }.sortedBy { it.startAt }
    val gaps = feeds.zipWithNext { a, c -> c.startAt - a.startAt }.filter { it in 15 * 60_000L..12 * 3600_000L }
    val avgGap = if (gaps.isNotEmpty()) gaps.average().toLong() else 0L

    ScreenScaffold("Patrones · 7 días", onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoCard("Tiempo entre tomas", if (avgGap > 0) Fmt.duration(avgGap) else "—", Modifier.weight(1f), sub = "promedio")
                InfoCard("Sueño diario", Fmt.duration(summaries.sumOf { it.sleepMs } / 7), Modifier.weight(1f), sub = "promedio")
            }
            SectionTitle("Horas de sueño")
            BarChart(summaries.map { it.sleepMs / 3600_000f }, labels, MaterialTheme.colorScheme.secondary) { "%.1f".format(it) }
            SectionTitle("Tomas por día")
            BarChart(summaries.map { it.feeds.toFloat() }, labels, MaterialTheme.colorScheme.primary) { it.toInt().toString() }
            if (summaries.any { it.bottleMl > 0 }) {
                SectionTitle("Biberón (${if (useOz) "oz" else "ml"})")
                BarChart(summaries.map { (if (useOz) it.bottleMl / 29.5735 else it.bottleMl).toFloat() }, labels, MaterialTheme.colorScheme.tertiary) { it.toInt().toString() }
            }
            SectionTitle("Pañales por día")
            BarChart(summaries.map { (it.wet + it.dirty).toFloat() }, labels, MaterialTheme.colorScheme.tertiary) { it.toInt().toString() }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun BarChart(values: List<Float>, labels: List<String>, color: Color, format: (Float) -> String) {
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(format(v), style = MaterialTheme.typography.labelSmall)
                Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp)) {
                    drawRoundRect(track, size = size, cornerRadius = CornerRadius(12f, 12f))
                    val bh = size.height * (v / max)
                    drawRoundRect(color, topLeft = Offset(0f, size.height - bh), size = Size(size.width, bh), cornerRadius = CornerRadius(12f, 12f))
                }
                Text(labels.getOrElse(i) { "" }, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
