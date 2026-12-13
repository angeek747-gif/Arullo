package com.arrullo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BabyChangingStation
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.Vaccines
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrullo.app.data.Bottle
import com.arrullo.app.data.Diaper
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Sleep
import com.arrullo.app.data.Timers
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.Routes
import com.arrullo.app.ui.ScreenScaffold
import com.arrullo.app.ui.components.BigActionButton
import com.arrullo.app.ui.components.ChoiceRow
import com.arrullo.app.ui.components.DateTimeButton
import com.arrullo.app.ui.components.EmptyHint
import com.arrullo.app.ui.components.NumberField
import com.arrullo.app.ui.components.rememberNow
import com.arrullo.app.ui.theme.ClockStyle
import org.json.JSONObject
import kotlin.math.roundToInt

private const val OZ = 29.5735

// ---------------- Pañal (hoja inferior, un toque) ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaperSheet(vm: AppViewModel, babyId: String, onDismiss: () -> Unit) {
    var color by remember { mutableStateOf<String?>(null) }
    var texture by remember { mutableStateOf<String?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    val save: (String) -> Unit = { kind ->
        val data = JSONObject().put("kind", kind)
        color?.let { data.put("color", it) }
        texture?.let { data.put("texture", it) }
        vm.act("Pañal anotado ✔") { logEvent(babyId, EventType.DIAPER, data = data) }
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("¿Qué tenía el pañal?", style = MaterialTheme.typography.titleLarge)
            Text("Un toque y listo. Los detalles son opcionales.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigActionButton("Pipí", Icons.Rounded.BabyChangingStation, { save(Diaper.WET) }, Modifier.weight(1f))
                BigActionButton("Popó", Icons.Rounded.BabyChangingStation, { save(Diaper.DIRTY) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigActionButton("Mixto", Icons.Rounded.BabyChangingStation, { save(Diaper.MIXED) }, Modifier.weight(1f))
                BigActionButton("Seco", Icons.Rounded.BabyChangingStation, { save(Diaper.DRY) }, Modifier.weight(1f))
            }
            TextButton(onClick = { showDetails = !showDetails }) {
                Text(if (showDetails) "Ocultar detalles" else "Añadir color y consistencia (antes de tocar)")
            }
            if (showDetails) {
                Text("Color", style = MaterialTheme.typography.labelLarge)
                ChoiceRow(Diaper.colors.map { it to it }, color, { color = if (color == it) null else it })
                Text("Consistencia", style = MaterialTheme.typography.labelLarge)
                ChoiceRow(Diaper.textures.map { it to it }, texture, { texture = if (texture == it) null else it })
                if (color == "Rojo" || color == "Negro" || color == "Blanco") {
                    Text(
                        "Ese color conviene comentarlo con el pediatra, sobre todo si se repite.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

// ---------------- Pecho ----------------

@Composable
fun BreastScreen(vm: AppViewModel, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val b = baby ?: return
    val now by rememberNow()
    val active by remember(b.id) { vm.repo.activeTimers(b.id) }.collectAsState(initial = emptyList())
    val lastBreast by remember(b.id) { vm.repo.latest(b.id, listOf(EventType.BREAST.name)) }.collectAsState(initial = null)
    val e = active.firstOrNull { it.type == EventType.BREAST.name }
    val d = e?.let { Timers.json(it) }
    val running = d?.let { Timers.isRunning(it) } ?: false
    val side = d?.optString("side")
    val (l, r) = d?.let { Timers.breastElapsed(it, now) } ?: (0L to 0L)
    var manual by remember { mutableStateOf(false) }

    ScreenScaffold("Pecho", onBack) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(Fmt.clock(l + r), style = ClockStyle)
            Text(
                when {
                    e == null -> lastBreast?.let { last ->
                        val ls = Timers.json(last).optString("side").ifBlank { Timers.json(last).optString("firstSide") }
                        "Última vez terminó en el ${if (ls == "L") "izquierdo" else "derecho"} · ${Fmt.ago(last.startAt, now)}"
                    } ?: "Toca el lado con el que empiezas"
                    running -> "Lado ${if (side == "L") "izquierdo" else "derecho"} en curso"
                    else -> "En pausa"
                },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SideButton("Izquierdo", l, running && side == "L", Modifier.weight(1f)) { vm.act { breastTap(b.id, "L") } }
                SideButton("Derecho", r, running && side == "R", Modifier.weight(1f)) { vm.act { breastTap(b.id, "R") } }
            }
            Text(
                "Toca un lado para empezar o cambiar; tócalo otra vez para pausar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (e != null) {
                Button(
                    onClick = { vm.act("Toma guardada 💛") { stopTimer(e) }; onBack() },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                ) { Text("Terminar toma") }
            }
            TextButton(onClick = { manual = !manual }) { Text(if (manual) "Cerrar registro manual" else "Anotar una toma pasada") }
            if (manual) ManualBreastForm(vm, b.id, onBack)
        }
    }
}

@Composable
private fun SideButton(label: String, ms: Long, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(150.dp),
        shape = MaterialTheme.shapes.large,
        color = if (active) c.primary else c.primaryContainer,
        contentColor = if (active) c.onPrimary else c.onPrimaryContainer,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.titleLarge)
            Text(Fmt.clock(ms), style = MaterialTheme.typography.headlineMedium)
            Text(if (active) "Toca para pausar" else "Toca para dar", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ManualBreastForm(vm: AppViewModel, babyId: String, onDone: () -> Unit) {
    var start by remember { mutableLongStateOf(System.currentTimeMillis() - 30 * 60_000L) }
    var left by remember { mutableStateOf("") }
    var right by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        DateTimeButton(start, { start = it }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Izquierdo", left, { left = it }, Modifier.weight(1f), suffix = "min")
            NumberField("Derecho", right, { right = it }, Modifier.weight(1f), suffix = "min")
        }
        val lMs = ((left.toDoubleOrNull() ?: 0.0) * 60_000).toLong()
        val rMs = ((right.toDoubleOrNull() ?: 0.0) * 60_000).toLong()
        OutlinedButton(
            onClick = {
                val data = JSONObject().put("leftMs", lMs).put("rightMs", rMs).put("runningSince", 0L)
                    .put("side", if (rMs > 0 && lMs == 0L) "R" else "L").put("firstSide", if (lMs > 0) "L" else "R")
                vm.act("Toma anotada 💛") { logEvent(babyId, EventType.BREAST, start, start + lMs + rMs, data) }
                onDone()
            },
            enabled = lMs + rMs > 0,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Guardar toma pasada") }
    }
}

// ---------------- Biberón ----------------

/** Número sin ceros sobrantes y con punto decimal (para los campos de texto). */
private fun plain(x: Double, decimals: Int): String =
    java.math.BigDecimal(x).setScale(decimals, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private const val BOTTLE_MAX_ML = 1000.0

@Composable
fun BottleScreen(vm: AppViewModel, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val b = baby ?: return
    val useOz = settings?.useOz ?: false
    var ml by remember { mutableStateOf(90.0) }
    var mlText by remember { mutableStateOf("90") }
    var ozText by remember { mutableStateOf(plain(90.0 / OZ, 2)) }
    var content by remember { mutableStateOf("formula") }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }

    // Fija la cantidad desde los botones y sincroniza ambos campos.
    fun setMl(v: Double) {
        ml = v.coerceIn(0.0, BOTTLE_MAX_ML)
        mlText = plain(ml, 0)
        ozText = plain(ml / OZ, 2)
    }
    // Ajustes finos: ±1 y ±10 ml, o ±0,1 y ±0,5 oz.
    val steps = if (useOz) listOf(-0.5, -0.1, 0.1, 0.5) else listOf(-10.0, -1.0, 1.0, 10.0)

    ScreenScaffold("Biberón", onBack) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(Fmt.volume(ml, useOz), style = ClockStyle)
            Text(
                "= ${Fmt.volume(ml, !useOz)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Cantidad exacta: escribe en ml o en oz y el otro campo se convierte solo.
            val mlField: @Composable (Modifier) -> Unit = { m ->
                NumberField("Mililitros", mlText, { t ->
                    mlText = t
                    ml = (t.toDoubleOrNull() ?: 0.0)
                    ozText = if (t.isBlank()) "" else plain(ml / OZ, 2)
                }, m, suffix = "ml")
            }
            val ozField: @Composable (Modifier) -> Unit = { m ->
                NumberField("Onzas", ozText, { t ->
                    ozText = t
                    ml = (t.toDoubleOrNull() ?: 0.0) * OZ
                    mlText = if (t.isBlank()) "" else plain(ml, 1)
                }, m, suffix = "oz")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (useOz) { ozField(Modifier.weight(1f)); mlField(Modifier.weight(1f)) }
                else { mlField(Modifier.weight(1f)); ozField(Modifier.weight(1f)) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEach { k ->
                    FilledTonalButton(
                        onClick = { setMl(ml + if (useOz) k * OZ else k) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        val a = kotlin.math.abs(k)
                        Text((if (k > 0) "+" else "−") + if (useOz) "%.1f".format(a) else "${a.roundToInt()}")
                    }
                }
            }
            Text(
                "Escribe la cantidad exacta o ajústala con los botones.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            ChoiceRow(Bottle.contents.toList(), content, { content = it })
            DateTimeButton(time, { time = it }, Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("Nota (opcional)") }, modifier = Modifier.fillMaxWidth())
            val valid = ml > 0 && ml <= BOTTLE_MAX_ML
            Button(
                onClick = {
                    vm.act("Biberón anotado 🍼") {
                        logEvent(b.id, EventType.BOTTLE, time, time, JSONObject().put("ml", ml).put("content", content), note)
                    }
                    onBack()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { Text(if (ml > BOTTLE_MAX_ML) "Cantidad demasiado alta" else "Guardar ${Fmt.volumeBoth(ml, useOz)}") }
        }
    }
}

// ---------------- Extracción ----------------

@Composable
fun PumpScreen(vm: AppViewModel, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val b = baby ?: return
    val useOz = settings?.useOz ?: false
    val now by rememberNow()
    val active by remember(b.id) { vm.repo.activeTimers(b.id) }.collectAsState(initial = emptyList())
    val e = active.firstOrNull { it.type == EventType.PUMP.name }
    var left by remember { mutableStateOf("") }
    var right by remember { mutableStateOf("") }
    val unit = if (useOz) "oz" else "ml"
    fun toMl(s: String) = (s.toDoubleOrNull() ?: 0.0) * if (useOz) OZ else 1.0

    ScreenScaffold("Extracción", onBack) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(Fmt.clock(e?.let { Timers.durationMs(it, now) } ?: 0L), style = ClockStyle)
            if (e == null) {
                Button(onClick = { vm.act { startTimer(b.id, EventType.PUMP) } }, modifier = Modifier.fillMaxWidth().height(60.dp)) {
                    Text("Iniciar cronómetro")
                }
            } else {
                FilledTonalButton(onClick = { vm.act { togglePause(e) } }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (Timers.isRunning(Timers.json(e))) "Pausar" else "Seguir")
                }
            }
            Text("¿Cuánto sacaste?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Izquierdo", left, { left = it }, Modifier.weight(1f), suffix = unit)
                NumberField("Derecho", right, { right = it }, Modifier.weight(1f), suffix = unit)
            }
            Button(
                onClick = {
                    val extra = JSONObject().put("mlLeft", toMl(left)).put("mlRight", toMl(right))
                    if (e != null) vm.act("Extracción guardada 🫙") { stopTimer(e, extra) }
                    else vm.act("Extracción guardada 🫙") { logEvent(b.id, EventType.PUMP, data = extra) }
                    onBack()
                },
                enabled = e != null || toMl(left) + toMl(right) > 0,
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { Text(if (e != null) "Terminar y guardar" else "Guardar sin cronómetro") }
        }
    }
}

// ---------------- Sueño ----------------

@Composable
fun SleepScreen(vm: AppViewModel, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val b = baby ?: return
    val now by rememberNow()
    val active by remember(b.id) { vm.repo.activeTimers(b.id) }.collectAsState(initial = emptyList())
    val e = active.firstOrNull { it.type == EventType.SLEEP.name }
    var start by remember { mutableLongStateOf(System.currentTimeMillis() - 60 * 60_000L) }
    var end by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var kind by remember { mutableStateOf(Sleep.NAP) }

    ScreenScaffold("Sueño", onBack) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (e != null) {
                Text("🌙 Durmiendo desde las ${Fmt.time(e.startAt)}", style = MaterialTheme.typography.titleMedium)
                Text(Fmt.clock(Timers.durationMs(e, now)), style = ClockStyle)
                Button(onClick = { vm.act("Sueño guardado 💛") { stopTimer(e) }; onBack() }, modifier = Modifier.fillMaxWidth().height(60.dp)) {
                    Text("Se despertó")
                }
                OutlinedButton(onClick = { vm.act { togglePause(e) } }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (Timers.isRunning(Timers.json(e))) "Pausa (se despertó un momento)" else "Volvió a dormirse")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigActionButton("Siesta", Icons.Rounded.Bedtime,
                        { vm.act("Que descanse 🌙") { startTimer(b.id, EventType.SLEEP, JSONObject().put("kind", Sleep.NAP)) } },
                        Modifier.weight(1f))
                    BigActionButton("Noche", Icons.Rounded.Bedtime,
                        { vm.act("Buenas noches 🌙") { startTimer(b.id, EventType.SLEEP, JSONObject().put("kind", Sleep.NIGHT)) } },
                        Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Anotar un sueño pasado", style = MaterialTheme.typography.titleMedium)
            ChoiceRow(listOf(Sleep.NAP to "Siesta", Sleep.NIGHT to "Noche"), kind, { kind = it })
            Text("Se durmió", style = MaterialTheme.typography.labelLarge)
            DateTimeButton(start, { start = it }, Modifier.fillMaxWidth())
            Text("Se despertó", style = MaterialTheme.typography.labelLarge)
            DateTimeButton(end, { end = it }, Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    vm.act("Sueño anotado 🌙") { logEvent(b.id, EventType.SLEEP, start, end, JSONObject().put("kind", kind)) }
                    onBack()
                },
                enabled = end > start,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Guardar sueño pasado") }
        }
    }
}

// ---------------- Más ----------------

@Composable
fun MoreScreen(onBack: () -> Unit, navigate: (String) -> Unit) {
    ScreenScaffold("Anotar otra cosa", onBack) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigActionButton("Sólidos", Icons.Rounded.Restaurant, { navigate(Routes.log(EventType.SOLIDS)) }, Modifier.weight(1f))
                BigActionButton("Temperatura", Icons.Rounded.Thermostat, { navigate(Routes.log(EventType.TEMP)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigActionButton("Medicina", Icons.Rounded.Medication, { navigate(Routes.log(EventType.MEDICINE)) }, Modifier.weight(1f))
                BigActionButton("Vacuna", Icons.Rounded.Vaccines, { navigate(Routes.log(EventType.VACCINE)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigActionButton("Actividad", Icons.Rounded.Toys, { navigate(Routes.log(EventType.ACTIVITY)) }, Modifier.weight(1f))
                BigActionButton("Nota", Icons.Rounded.Edit, { navigate(Routes.log(EventType.NOTE)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigActionButton("Sueño pasado", Icons.Rounded.Bedtime, { navigate(Routes.SLEEP) }, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------- Formularios simples ----------------

@Composable
fun LogFormScreen(vm: AppViewModel, type: EventType, onBack: () -> Unit) {
    val baby by vm.baby.collectAsStateWithLifecycle()
    val b = baby ?: return
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var a by remember { mutableStateOf("") } // campo principal
    var c by remember { mutableStateOf("") } // campo secundario
    var choice by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }

    ScreenScaffold("${type.emoji} ${type.label}", onBack) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (type) {
                EventType.SOLIDS -> {
                    OutlinedTextField(a, { a = it }, label = { Text("Alimento (ej. puré de auyama)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(c, { c = it }, label = { Text("Cantidad (ej. 3 cucharadas)") }, modifier = Modifier.fillMaxWidth())
                    Text("¿Cómo le cayó?", style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(listOf("Le gustó", "Normal", "No le gustó", "Posible reacción").map { it to it }, choice, { choice = it })
                }
                EventType.TEMP -> {
                    NumberField("Temperatura", a, { a = it }, Modifier.fillMaxWidth(), suffix = "°C")
                    val t = a.toDoubleOrNull()
                    if (t != null && t >= 38.0) {
                        Text(
                            "38 °C o más es fiebre. En menores de 3 meses, consulta al pediatra o a urgencias de inmediato.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                EventType.MEDICINE -> {
                    OutlinedTextField(a, { a = it }, label = { Text("Medicina") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(c, { c = it }, label = { Text("Dosis indicada por el pediatra") }, modifier = Modifier.fillMaxWidth())
                }
                EventType.VACCINE -> {
                    OutlinedTextField(a, { a = it }, label = { Text("Vacuna") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(c, { c = it }, label = { Text("Dosis (ej. 1ª, refuerzo)") }, modifier = Modifier.fillMaxWidth())
                }
                EventType.ACTIVITY -> {
                    ChoiceRow(listOf("Boca abajo", "Baño", "Juego", "Paseo", "Lectura").map { it to it }, choice, { choice = it })
                    NumberField("Duración", a, { a = it }, Modifier.fillMaxWidth(), suffix = "min")
                }
                else -> Unit
            }
            OutlinedTextField(
                note, { note = it },
                label = { Text(if (type == EventType.NOTE) "Escribe tu nota" else "Nota (opcional)") },
                minLines = if (type == EventType.NOTE) 4 else 1,
                modifier = Modifier.fillMaxWidth(),
            )
            DateTimeButton(time, { time = it }, Modifier.fillMaxWidth())
            val data = JSONObject()
            val valid = when (type) {
                EventType.SOLIDS -> { data.put("food", a.trim()).put("amount", c.trim()).put("reaction", choice ?: ""); a.isNotBlank() }
                EventType.TEMP -> { a.toDoubleOrNull()?.let { data.put("celsius", it) }; (a.toDoubleOrNull() ?: 0.0) in 30.0..45.0 }
                EventType.MEDICINE, EventType.VACCINE -> { data.put("name", a.trim()).put("dose", c.trim()); a.isNotBlank() }
                EventType.ACTIVITY -> { data.put("kind", choice ?: "").put("minutes", a.toDoubleOrNull()?.toInt() ?: 0); choice != null }
                EventType.NOTE -> note.isNotBlank()
                else -> true
            }
            Button(
                onClick = {
                    vm.act("Anotado ✔") { logEvent(b.id, type, time, time, data, note) }
                    onBack()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Guardar") }
            if (type == EventType.NOTE || type == EventType.TEMP) {
                EmptyHint("Todo queda en el resumen PDF para el pediatra.")
            }
        }
    }
}
