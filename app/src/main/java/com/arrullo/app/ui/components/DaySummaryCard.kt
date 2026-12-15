package com.arrullo.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.DayReading
import com.arrullo.app.data.DayShare
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Stats
import java.time.LocalDate

/**
 * Resumen del día con su lectura orientativa.
 * [events] debe incluir los registros de [day] y de los dos días anteriores.
 */
@Composable
fun DaySummaryCard(
    baby: BabyEntity,
    events: List<EventEntity>,
    day: LocalDate,
    now: Long,
    useOz: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val minute = now / 60_000L // se recalcula una vez por minuto, no cada segundo
    val isToday = day == Fmt.toLocalDate(now)
    val summary = remember(events, day, minute) { Stats.summarize(day, events, now) }
    val previous = remember(events, day, minute) { Stats.previous(day, events, now) }
    val findings = remember(events, day, minute, baby.birthDate) {
        val to = if (isToday) now + 1 else Fmt.startOfDay(day.plusDays(1))
        val from = if (isToday) to - DayReading.DAY_MS else Fmt.startOfDay(day)
        DayReading.read(baby.birthDate, events, from, to, current = isToday)
    }
    val title = if (isToday) "Resumen de hoy" else "Resumen del día"
    val previousLabel = if (isToday) "vs. ayer a esta hora" else "vs. el día anterior"

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
    ) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (previous != null) {
                        Text(previousLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
                IconButton(onClick = {
                    shareText(context, DayShare.text(baby.name, Fmt.day(day), summary, previous, previousLabel, findings, useOz))
                }) { Icon(Icons.Rounded.Share, contentDescription = "Compartir resumen") }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DayShare.lines(summary, previous, useOz).forEach { line ->
                    Row {
                        Text(line.emoji, Modifier.width(30.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(line.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text(line.value, style = MaterialTheme.typography.titleSmall)
                                line.delta?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                            line.details.forEach {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (findings.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
                Text("Lectura del día", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (isToday) "Últimas 24 horas · ${Fmt.age(baby.birthDate, now)}" else "Día completo",
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                )
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    findings.forEach { f ->
                        val alert = f.level == DayReading.Level.ALERT
                        Row {
                            Text(DayShare.symbol(f.level), Modifier.width(30.dp))
                            Text(
                                f.text,
                                style = if (alert) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                color = if (alert) colors.error else colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Text(
                        "${DayReading.DISCLAIMER} ${DayReading.ALWAYS}",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Compartir resumen"))
}
