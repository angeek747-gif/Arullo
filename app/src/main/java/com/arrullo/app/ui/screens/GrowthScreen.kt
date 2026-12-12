package com.arrullo.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.GrowthEntity
import com.arrullo.app.growth.Indicator
import com.arrullo.app.growth.Milestones
import com.arrullo.app.growth.WhoGrowth
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.ScreenScaffold
import com.arrullo.app.ui.components.ChoiceRow
import com.arrullo.app.ui.components.DateTimeButton
import com.arrullo.app.ui.components.EmptyHint
import com.arrullo.app.ui.components.InfoCard
import com.arrullo.app.ui.components.NumberField
import com.arrullo.app.ui.components.SectionTitle
import kotlin.math.roundToInt

@Composable
fun GrowthScreen(vm: AppViewModel) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val b = baby ?: return
    var tab by remember { mutableIntStateOf(0) }
    ScreenScaffold("Crecer") {
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Curvas OMS") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Hitos") })
        }
        if (tab == 0) GrowthTab(vm, b, Modifier.weight(1f)) else MilestonesTab(vm, b, Modifier.weight(1f))
    }
}

@Composable
private fun GrowthTab(vm: AppViewModel, b: BabyEntity, modifier: Modifier) {
    val growth by remember(b.id) { vm.repo.growth(b.id) }.collectAsState(initial = emptyList())
    var indicator by remember { mutableStateOf(Indicator.WEIGHT) }
    var adding by remember { mutableStateOf(false) }
    val who = vm.who
    val points = growth.mapNotNull { g ->
        val v = when (indicator) {
            Indicator.WEIGHT -> g.weightKg
            Indicator.LENGTH -> g.lengthCm
            Indicator.HEAD -> g.headCm
        }
        v?.let { Fmt.ageMonths(b.birthDate, g.date) to it }
    }
    val last = points.lastOrNull()
    val lastPct = last?.let { who.percentile(indicator, b.sex, it.first, it.second) }

    Column(modifier) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            item {
                ChoiceRow(Indicator.entries.map { it.name to it.label }, indicator.name, { indicator = Indicator.valueOf(it) },
                    Modifier.padding(top = 12.dp))
                if (last != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        InfoCard("Última medida", "%.2f %s".format(last.second, indicator.unit), Modifier.weight(1f))
                        InfoCard("Percentil OMS", lastPct?.let { "P${it.roundToInt()}" } ?: "—", Modifier.weight(1f),
                            sub = "de cada 100 bebés", highlight = true)
                    }
                }
                GrowthChart(who, b, indicator, points)
                Text(
                    "Las curvas muestran los percentiles 3, 15, 50, 85 y 97 de la OMS. Lo importante es que siga su curva; ante dudas, consulta al pediatra.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SectionTitle("Medidas")
            }
            if (growth.isEmpty()) item { EmptyHint("Añade la primera medida de la consulta.") }
            items(growth.reversed(), key = { it.id }) { g -> GrowthRow(g, b) { vm.act("Medida borrada") { deleteGrowth(g) } } }
            item { androidx.compose.foundation.layout.Spacer(Modifier.height(80.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("Nueva medida") },
            modifier = Modifier.align(Alignment.End).padding(16.dp),
        )
    }
    if (adding) AddGrowthDialog(onDismiss = { adding = false }) { date, w, l, h ->
        vm.act("Medida guardada 📏") { addGrowth(b.id, date, w, l, h) }
        adding = false
    }
}

@Composable
private fun GrowthRow(g: GrowthEntity, b: BabyEntity, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${Fmt.date(g.date)} · ${Fmt.age(b.birthDate, g.date)}", style = MaterialTheme.typography.titleSmall)
            val parts = listOfNotNull(
                g.weightKg?.let { "%.2f kg".format(it) },
                g.lengthCm?.let { "%.1f cm".format(it) },
                g.headCm?.let { "PC %.1f cm".format(it) },
            )
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Borrar") }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun GrowthChart(who: WhoGrowth, b: BabyEntity, indicator: Indicator, points: List<Pair<Double, Double>>) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val ageNow = Fmt.ageMonths(b.birthDate, System.currentTimeMillis())
    val maxMonth = (maxOf(ageNow, points.maxOfOrNull { it.first } ?: 0.0) + 2).coerceIn(6.0, who.maxMonth.toDouble())
    val lo = who.valueAt(indicator, b.sex, 0.0, -2.2) ?: 0.0
    val hi = who.valueAt(indicator, b.sex, maxMonth, 2.2) ?: 1.0
    val minY = minOf(lo, points.minOfOrNull { it.second } ?: lo)
    val maxY = maxOf(hi, points.maxOfOrNull { it.second } ?: hi)
    val labelStyle = TextStyle(fontSize = 10.sp, color = colors.onSurfaceVariant)

    Canvas(Modifier.fillMaxWidth().height(260.dp).padding(vertical = 12.dp)) {
        val left = 36f
        val right = size.width - 34f
        val top = 8f
        val bottom = size.height - 24f
        fun px(m: Double) = (left + (m / maxMonth) * (right - left)).toFloat()
        fun py(v: Double) = (bottom - ((v - minY) / (maxY - minY)) * (bottom - top)).toFloat()

        val stepM = if (maxMonth > 12) 3 else 1
        var m = 0
        while (m <= maxMonth) {
            drawLine(colors.outlineVariant, Offset(px(m.toDouble()), top), Offset(px(m.toDouble()), bottom), 1f)
            drawText(measurer, "${m}m", Offset(px(m.toDouble()) - 8f, bottom + 4f), labelStyle)
            m += stepM
        }
        val range = maxY - minY
        val stepY = when { range > 30 -> 5.0; range > 12 -> 2.0; else -> 1.0 }
        var y = kotlin.math.ceil(minY / stepY) * stepY
        while (y <= maxY) {
            drawLine(colors.outlineVariant, Offset(left, py(y)), Offset(right, py(y)), 1f)
            drawText(measurer, y.roundToInt().toString(), Offset(2f, py(y) - 8f), labelStyle)
            y += stepY
        }
        WhoGrowth.CURVES.forEach { (label, z) ->
            val path = Path()
            var mm = 0.0
            var first = true
            while (mm <= maxMonth) {
                val v = who.valueAt(indicator, b.sex, mm, z) ?: break
                if (first) { path.moveTo(px(mm), py(v)); first = false } else path.lineTo(px(mm), py(v))
                mm += 0.25
            }
            drawPath(path, if (z == 0.0) colors.secondary else colors.secondary.copy(alpha = 0.35f),
                style = Stroke(width = if (z == 0.0) 4f else 2f))
            who.valueAt(indicator, b.sex, maxMonth, z)?.let {
                drawText(measurer, label, Offset(right + 2f, py(it) - 7f), labelStyle)
            }
        }
        if (points.size > 1) {
            val p = Path()
            points.forEachIndexed { i, (mo, v) -> if (i == 0) p.moveTo(px(mo), py(v)) else p.lineTo(px(mo), py(v)) }
            drawPath(p, colors.primary, style = Stroke(width = 4f))
        }
        points.forEach { (mo, v) -> drawCircle(colors.primary, radius = 8f, center = Offset(px(mo), py(v))) }
    }
}

@Composable
private fun AddGrowthDialog(onDismiss: () -> Unit, onSave: (Long, Double?, Double?, Double?) -> Unit) {
    var date by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var w by remember { mutableStateOf("") }
    var l by remember { mutableStateOf("") }
    var h by remember { mutableStateOf("") }
    val wv = w.toDoubleOrNull()?.takeIf { it in 0.5..40.0 }
    val lv = l.toDoubleOrNull()?.takeIf { it in 30.0..130.0 }
    val hv = h.toDoubleOrNull()?.takeIf { it in 20.0..60.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva medida") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateTimeButton(date, { date = it }, Modifier.fillMaxWidth(), dateOnly = true)
                NumberField("Peso", w, { w = it }, Modifier.fillMaxWidth(), suffix = "kg")
                NumberField("Talla", l, { l = it }, Modifier.fillMaxWidth(), suffix = "cm")
                NumberField("Perímetro cefálico", h, { h = it }, Modifier.fillMaxWidth(), suffix = "cm")
                Text("Puedes rellenar solo lo que tengas.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(date, wv, lv, hv) }, enabled = wv != null || lv != null || hv != null) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun MilestonesTab(vm: AppViewModel, b: BabyEntity, modifier: Modifier) {
    val done by remember(b.id) { vm.repo.milestones(b.id) }.collectAsState(initial = emptyList())
    val doneMap = done.associateBy { it.key }
    val ageMonths = Fmt.ageMonths(b.birthDate, System.currentTimeMillis())
    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            Text(
                "Guía orientativa: cada bebé tiene su ritmo. Si algo te preocupa, coméntalo con el pediatra.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Milestones.months.forEach { month ->
            item(key = "h$month") {
                SectionTitle(
                    (if (month < 12) "$month meses" else if (month % 12 == 0) "${month / 12} año${if (month >= 24) "s" else ""}" else "$month meses") +
                        if (ageMonths >= month - 1 && ageMonths < month + 2) "  · ahora" else ""
                )
            }
            items(Milestones.all.filter { it.month == month }, key = { it.key }) { ms ->
                val achieved = doneMap[ms.key]
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = achieved != null, onCheckedChange = { vm.act { toggleMilestone(b.id, ms.key, it) } })
                    Column(Modifier.weight(1f)) {
                        Text(ms.text, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            ms.area + (achieved?.let { " · lo logró el ${Fmt.date(it.achievedAt)}" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
