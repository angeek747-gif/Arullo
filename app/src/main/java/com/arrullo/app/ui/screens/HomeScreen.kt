package com.arrullo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BabyChangingStation
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Timers
import com.arrullo.app.data.describe
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.Routes
import com.arrullo.app.ui.components.BigActionButton
import com.arrullo.app.ui.components.DaySummaryCard
import com.arrullo.app.ui.components.EditEventDialog
import com.arrullo.app.ui.components.EmptyHint
import com.arrullo.app.ui.components.EventRow
import com.arrullo.app.ui.components.InfoCard
import com.arrullo.app.ui.components.SectionTitle
import com.arrullo.app.ui.components.rememberNow
import com.arrullo.app.ui.theme.ClockStyle

@Composable
fun HomeScreen(vm: AppViewModel, navigate: (String) -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val babies by vm.babies.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val b = baby
    if (b == null) {
        EmptyHint("Preparando los datos de tu familia…\nSi acabas de unirte, espera unos segundos con internet.")
        return
    }
    val useOz = settings?.useOz ?: false
    val now by rememberNow()
    val today = Fmt.toLocalDate(now)
    // Dos días hacia atrás: para comparar con ayer y repartir el sueño que cruza la medianoche.
    val recent by remember(b.id, today) {
        vm.repo.eventsBetween(b.id, Fmt.startOfDay(today.minusDays(2)), Fmt.startOfDay(today.plusDays(1)))
    }.collectAsState(initial = null)
    val events = remember(recent, today) { recent.orEmpty().filter { it.startAt >= Fmt.startOfDay(today) } }
    val active by remember(b.id) { vm.repo.activeTimers(b.id) }.collectAsState(initial = emptyList())
    val lastFeed by remember(b.id) { vm.repo.latest(b.id, EventType.FEEDS) }.collectAsState(initial = null)
    val lastDiaper by remember(b.id) { vm.repo.latest(b.id, listOf(EventType.DIAPER.name)) }.collectAsState(initial = null)
    val lastSleep by remember(b.id) { vm.repo.latest(b.id, listOf(EventType.SLEEP.name)) }.collectAsState(initial = null)
    var editing by remember { mutableStateOf<EventEntity?>(null) }
    var diaperOpen by remember { mutableStateOf(false) }

    val breastActive = active.firstOrNull { it.type == EventType.BREAST.name }
    val sleepActive = active.firstOrNull { it.type == EventType.SLEEP.name }

    Column(Modifier.fillMaxSize()) {
        BabyHeader(b, babies, now) { vm.act { selectBaby(it) } }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoCard(
                        "Última toma",
                        lastFeed?.let { Fmt.ago(it.startAt, now) } ?: "—",
                        Modifier.weight(1f),
                        sub = lastFeed?.let { "${EventType.of(it.type).label} · ${Fmt.time(it.startAt)}" },
                    )
                    InfoCard(
                        "Último pañal",
                        lastDiaper?.let { Fmt.ago(it.startAt, now) } ?: "—",
                        Modifier.weight(1f),
                        sub = lastDiaper?.describe(useOz),
                    )
                    InfoCard(
                        if (sleepActive != null) "Durmiendo" else "Despierto",
                        when {
                            sleepActive != null -> Fmt.clock(Timers.durationMs(sleepActive, now))
                            lastSleep?.endAt != null -> Fmt.duration(now - lastSleep!!.endAt!!)
                            else -> "—"
                        },
                        Modifier.weight(1f),
                        sub = sleepActive?.let { "desde ${Fmt.time(it.startAt)}" },
                        highlight = sleepActive != null,
                    )
                }
            }
            items(active, key = { "active_" + it.id }) { e ->
                ActiveTimerCard(e, now, vm) {
                    navigate(when (EventType.of(e.type)) {
                        EventType.BREAST -> Routes.BREAST
                        EventType.PUMP -> Routes.PUMP
                        else -> Routes.SLEEP
                    })
                }
            }
            recent?.let { list ->
                item(key = "summary") { DaySummaryCard(b, list, today, now, useOz, Modifier.padding(top = 8.dp)) }
            }
            item { SectionTitle("Registros de hoy") }
            if (events.isEmpty()) {
                item { EmptyHint("Todavía no hay registros hoy. Usa los botones de abajo 👇") }
            }
            items(events, key = { it.id }) { e ->
                EventRow(e, useOz, now) { editing = e }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
        // Zona de botones grandes, abajo, al alcance del pulgar.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigActionButton(
                        "Pecho", Icons.Rounded.Favorite, { navigate(Routes.BREAST) }, Modifier.weight(1f),
                        active = breastActive != null,
                        sublabel = breastActive?.let { Fmt.clock(Timers.durationMs(it, now)) },
                    )
                    BigActionButton("Biberón", Icons.Rounded.LocalDrink, { navigate(Routes.BOTTLE) }, Modifier.weight(1f))
                    BigActionButton(
                        if (sleepActive != null) "Despertó" else "Dormir", Icons.Rounded.Bedtime,
                        {
                            vm.act(if (sleepActive != null) "Sueño terminado 💛" else "Que descanse 🌙") { toggleSleep(b.id) }
                        },
                        Modifier.weight(1f),
                        active = sleepActive != null,
                        sublabel = sleepActive?.let { Fmt.clock(Timers.durationMs(it, now)) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigActionButton("Pañal", Icons.Rounded.BabyChangingStation, { diaperOpen = true }, Modifier.weight(1f))
                    BigActionButton("Extracción", Icons.Rounded.WaterDrop, { navigate(Routes.PUMP) }, Modifier.weight(1f))
                    BigActionButton("Más", Icons.Rounded.MoreHoriz, { navigate(Routes.MORE) }, Modifier.weight(1f))
                }
            }
        }
    }

    if (diaperOpen) DiaperSheet(vm, b.id) { diaperOpen = false }
    editing?.let { e ->
        EditEventDialog(
            e,
            onDismiss = { editing = null },
            onSave = { vm.act("Cambios guardados") { updateEvent(it) }; editing = null },
            onDelete = { vm.act("Registro borrado") { deleteEvent(it) }; editing = null },
        )
    }
}

@Composable
private fun BabyHeader(baby: BabyEntity, babies: List<BabyEntity>, now: Long, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Box {
                TextButton(onClick = { if (babies.size > 1) open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text(baby.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    if (babies.size > 1) Icon(Icons.Rounded.ExpandMore, contentDescription = "Cambiar de bebé")
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    babies.forEach {
                        DropdownMenuItem(text = { Text(it.name) }, onClick = { open = false; onSelect(it.id) })
                    }
                }
            }
            Text(Fmt.age(baby.birthDate, now), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Tarjeta de un cronómetro en curso, con controles rápidos. */
@Composable
fun ActiveTimerCard(e: EventEntity, now: Long, vm: AppViewModel, onOpen: () -> Unit) {
    val type = EventType.of(e.type)
    val d = Timers.json(e)
    val running = Timers.isRunning(d)
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "${type.emoji} ${type.label}" + if (!running) " · en pausa" else "",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(Fmt.clock(Timers.durationMs(e, now)), style = ClockStyle.copy(fontSize = ClockStyle.fontSize * 0.7f))
            if (type == EventType.BREAST) {
                val (l, r) = Timers.breastElapsed(d, now)
                Text("Izq ${Fmt.clock(l)}  ·  Der ${Fmt.clock(r)}", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.act { togglePause(e) } }) {
                    Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(if (running) " Pausar" else " Seguir")
                }
                if (type == EventType.BREAST) {
                    FilledTonalButton(onClick = {
                        val other = if (d.optString("side") == "L") "R" else "L"
                        vm.act { breastTap(e.babyId, other) }
                    }) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                        Text(" Lado")
                    }
                }
                FilledTonalButton(onClick = { vm.act("Guardado 💛") { stopTimer(e) } }) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Text(" Fin")
                }
            }
        }
    }
}
