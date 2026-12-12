package com.arrullo.app.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.describe
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Hora actual que se refresca sola (para los cronómetros en pantalla). */
@Composable
fun rememberNow(intervalMs: Long = 1000L): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(intervalMs)
    }
}

/** Botón grande pensado para el pulgar a las 3 de la madrugada. */
@Composable
fun BigActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    sublabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(84.dp),
        shape = MaterialTheme.shapes.large,
        color = if (active) colors.primary else colors.primaryContainer,
        contentColor = if (active) colors.onPrimary else colors.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (sublabel != null) {
                Text(sublabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun InfoCard(title: String, value: String, modifier: Modifier = Modifier, sub: String? = null, highlight: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (highlight) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (highlight) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

/** Fila de opciones tipo "chip". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceRow(options: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = selected == key, onClick = { onSelect(key) }, label = { Text(label) })
        }
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, suffix: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.replace(',', '.').filter { it.isDigit() || it == '.' }) },
        label = { Text(label) },
        suffix = if (suffix != null) { { Text(suffix) } } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** Botón que muestra una fecha/hora y abre los selectores del sistema. */
@Composable
fun DateTimeButton(millis: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier, dateOnly: Boolean = false) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = { if (dateOnly) pickDate(context, millis, onChange) else pickDateTime(context, millis, onChange) },
        modifier = modifier,
    ) {
        Text(if (dateOnly) Fmt.date(millis) else "${Fmt.day(Fmt.toLocalDate(millis))} · ${Fmt.time(millis)}")
    }
}

fun pickDate(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val d = Fmt.toLocalDate(initial)
    DatePickerDialog(context, { _, y, m, day ->
        onPicked(Fmt.startOfDay(LocalDate.of(y, m + 1, day)) + 12 * 3600_000L)
    }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

fun pickDateTime(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val dt = Fmt.toLocalDateTime(initial)
    DatePickerDialog(context, { _, y, m, day ->
        TimePickerDialog(context, { _, h, min ->
            val picked = LocalDateTime.of(y, m + 1, day, h, min)
            onPicked(picked.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }, dt.hour, dt.minute, true).show()
    }, dt.year, dt.monthValue - 1, dt.dayOfMonth).show()
}

/** Una fila de la línea de tiempo. */
@Composable
fun EventRow(e: EventEntity, useOz: Boolean, now: Long, onClick: () -> Unit) {
    val type = EventType.of(e.type)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Fmt.time(e.startAt), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(52.dp))
        Text(type.emoji, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
        Column(Modifier.weight(1f)) {
            Text(type.label, style = MaterialTheme.typography.titleSmall)
            val desc = e.describe(useOz, now)
            if (desc.isNotBlank()) {
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (e.createdBy.isNotBlank()) {
            Text(e.createdBy, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Editar hora/nota o borrar un registro. */
@Composable
fun EditEventDialog(
    e: EventEntity,
    onDismiss: () -> Unit,
    onSave: (EventEntity) -> Unit,
    onDelete: (EventEntity) -> Unit,
) {
    var start by remember { mutableLongStateOf(e.startAt) }
    var end by remember { mutableStateOf(e.endAt) }
    var note by remember { mutableStateOf(e.note) }
    var confirmDelete by remember { mutableStateOf(false) }
    val type = EventType.of(e.type)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${type.emoji} ${type.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Empezó", style = MaterialTheme.typography.labelMedium)
                DateTimeButton(start, { start = it }, Modifier.fillMaxWidth())
                if (type in EventType.TIMED && end != null) {
                    Text("Terminó", style = MaterialTheme.typography.labelMedium)
                    DateTimeButton(end ?: start, { end = it }, Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Nota") }, modifier = Modifier.fillMaxWidth())
                if (confirmDelete) {
                    Text("¿Seguro? Se borrará también en los otros teléfonos.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val endFixed = end?.let { maxOf(it, start) }
                // Si se cambian las horas de un registro terminado, la duración pasa a ser fin - inicio.
                val data = if (endFixed != e.endAt || start != e.startAt) dropAccumulated(e) else e.data
                onSave(e.copy(startAt = start, endAt = endFixed, note = note.trim(), data = data))
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = { if (confirmDelete) onDelete(e) else confirmDelete = true }) {
                Text(if (confirmDelete) "Sí, borrar" else "Borrar", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

private fun dropAccumulated(e: EventEntity): String {
    if (e.endAt == null || EventType.of(e.type) == EventType.BREAST) return e.data
    val d = runCatching { org.json.JSONObject(e.data) }.getOrDefault(org.json.JSONObject())
    d.remove("accMs")
    d.remove("runningSince")
    return d.toString()
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(24.dp),
    )
}

val BabyColors = listOf(
    Color(0xFFF4A38C), Color(0xFF8FB9A8), Color(0xFFE0A458), Color(0xFFB7A3D9), Color(0xFF8DB3D9), Color(0xFFE38FAD),
)
