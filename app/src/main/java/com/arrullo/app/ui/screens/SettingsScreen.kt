package com.arrullo.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrullo.app.BuildConfig
import com.arrullo.app.data.BabyEntity
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.ThemeMode
import com.arrullo.app.export.Backup
import com.arrullo.app.export.PdfExporter
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.ScreenScaffold
import com.arrullo.app.ui.components.BabyColors
import com.arrullo.app.ui.components.ChoiceRow
import com.arrullo.app.ui.components.DateTimeButton
import com.arrullo.app.ui.components.SectionTitle
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val babies by vm.babies.collectAsStateWithLifecycle()
    val baby by vm.baby.collectAsStateWithLifecycle()
    val caregivers by remember { vm.repo.caregivers() }.collectAsState(initial = emptyList())
    val s = settings ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingBaby by remember { mutableStateOf<BabyEntity?>(null) }
    var addingBaby by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var pdfDays by remember { mutableIntStateOf(14) }
    var busy by remember { mutableStateOf(false) }
    var joiningOther by remember { mutableStateOf(false) }
    val lanPeers by vm.sync.lanPeers.collectAsStateWithLifecycle()
    val online by vm.sync.internetConnected.collectAsStateWithLifecycle()

    if (joiningOther) {
        AlertDialog(
            onDismissRequest = { joiningOther = false },
            title = { Text("Unirme a otra familia") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Este teléfono pasará a mostrar los datos de la otra familia. Lo anotado aquí hasta ahora no se borra, pero dejará de verse.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    JoinFamilyForm(vm, onJoined = { joiningOther = false })
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { joiningOther = false }) { Text("Cancelar") } },
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { Backup.export(context, uri) }
                .onSuccess { vm.toast("Copia guardada ($it registros) ✔") }
                .onFailure { vm.toast(it.message ?: "No se pudo guardar la copia") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { Backup.import(context, uri) }
                .onSuccess { vm.toast("Copia restaurada: $it registros ✔") }
                .onFailure { vm.toast(it.message ?: "No se pudo leer la copia") }
        }
    }

    ScreenScaffold("Familia y ajustes") {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {

            // ---------- Familia ----------
            SectionTitle("Invitar a tu pareja o cuidadores")
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Código familiar", style = MaterialTheme.typography.labelLarge)
                    Text(s.inviteCode.chunked(3).joinToString(" "), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
                    Text(
                        "En el otro teléfono: instala Arrullo › “Tengo un código” y escríbelo con esta app abierta. " +
                            "Funciona por Wi-Fi o por internet; verán lo mismo en ambos teléfonos.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    FilledTonalButton(onClick = {
                        val text = "Únete a nuestra familia en Arrullo para anotar juntos lo del bebé. Código: ${s.inviteCode}"
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Compartir código"))
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Text("  Compartir código")
                    }
                    HorizontalDivider()
                    Text("Sincronización", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (lanPeers > 0) "📶 Wi-Fi: conectado con $lanPeers teléfono" + (if (lanPeers > 1) "s" else "")
                        else "📶 Wi-Fi: buscando otro teléfono en esta red",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (online) "🌐 Internet: conectado (cifrado)" else "🌐 Internet: sin conexión, se enviará al volver",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { joiningOther = true }) { Text("Unirme a la familia de otro teléfono") }
                }
            }
            SectionTitle("Quién anota")
            caregivers.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name + if (c.id == s.myId) " (tú)" else "", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (c.id == s.myId) TextButton(onClick = { editingName = true }) { Text("Cambiar nombre") }
                }
            }

            // ---------- Bebés ----------
            SectionTitle("Bebés")
            babies.forEach { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).background(BabyColors[b.colorIndex.mod(BabyColors.size)], CircleShape))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(b.name + if (b.id == baby?.id) " · elegido" else "", style = MaterialTheme.typography.bodyLarge)
                        Text("${Fmt.age(b.birthDate)} · nació el ${Fmt.date(b.birthDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { vm.act { selectBaby(b.id) } }) { Text("Elegir") }
                    TextButton(onClick = { editingBaby = b }) { Text("Editar") }
                }
            }
            OutlinedButton(onClick = { addingBaby = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text("  Añadir bebé (gemelos, hermanos)")
            }

            // ---------- Apariencia ----------
            SectionTitle("Modo noche")
            ChoiceRow(
                listOf(ThemeMode.AUTO.name to "Por horario", ThemeMode.SYSTEM.name to "Como el teléfono", ThemeMode.LIGHT.name to "Día", ThemeMode.DARK.name to "Noche"),
                s.themeMode.name,
                { vm.act { setThemeMode(ThemeMode.valueOf(it)) } },
            )
            if (s.themeMode == ThemeMode.AUTO) {
                Text("Colores suaves de noche entre las ${s.nightStart}:00 y las ${s.nightEnd}:00", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Empieza", modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.act { setNightHours(s.nightStart - 1, s.nightEnd) } }) { Text("−") }
                    Text("${s.nightStart}:00")
                    TextButton(onClick = { vm.act { setNightHours(s.nightStart + 1, s.nightEnd) } }) { Text("+") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Termina", modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.act { setNightHours(s.nightStart, s.nightEnd - 1) } }) { Text("−") }
                    Text("${s.nightEnd}:00")
                    TextButton(onClick = { vm.act { setNightHours(s.nightStart, s.nightEnd + 1) } }) { Text("+") }
                }
            }
            SectionTitle("Unidades")
            ChoiceRow(listOf("ml" to "Mililitros (ml)", "oz" to "Onzas (oz)"), if (s.useOz) "oz" else "ml", { vm.act { setUseOz(it == "oz") } })

            // ---------- Datos ----------
            SectionTitle("Resumen PDF para el pediatra")
            ChoiceRow(listOf("7" to "7 días", "14" to "14 días", "30" to "30 días"), pdfDays.toString(), { pdfDays = it.toInt() })
            Button(
                onClick = {
                    val b = baby ?: return@Button
                    busy = true
                    scope.launch {
                        runCatching { PdfExporter.export(context, b, pdfDays, s.useOz) }
                            .onSuccess { PdfExporter.share(context, it) }
                            .onFailure { vm.toast("No se pudo crear el PDF") }
                        busy = false
                    }
                },
                enabled = !busy && baby != null,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
            ) { Text(if (busy) "Creando PDF…" else "Crear y compartir PDF") }

            SectionTitle("Copia de seguridad")
            Text(
                "Además de la nube familiar, guarda una copia en un archivo (Drive, correo, memoria). Al restaurar no se duplica nada.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = { exportLauncher.launch("Arrullo_copia_${LocalDate.now()}.json") }, modifier = Modifier.weight(1f)) { Text("Guardar copia") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f)) { Text("Restaurar") }
            }

            HorizontalDivider(Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text("Arrullo ${BuildConfig.VERSION_NAME} · gratis, sin anuncios", style = MaterialTheme.typography.bodySmall)
            Text(
                "Curvas de crecimiento: Patrones de Crecimiento Infantil de la OMS. Tipografía Nunito (licencia OFL). Esta app no sustituye el consejo médico.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (editingName) {
        var name by remember { mutableStateOf(s.myName) }
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text("Tu nombre") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.act { setMyName(name) }; editingName = false }, enabled = name.isNotBlank()) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editingName = false }) { Text("Cancelar") } },
        )
    }
    if (addingBaby || editingBaby != null) {
        BabyDialog(
            baby = editingBaby,
            canDelete = babies.size > 1,
            onDismiss = { addingBaby = false; editingBaby = null },
            onSave = { name, birth, sex, color ->
                vm.act("Guardado ✔") { saveBaby(editingBaby?.id, name, birth, sex, color) }
                addingBaby = false
                editingBaby = null
            },
            onDelete = {
                editingBaby?.let { b -> vm.act("Bebé eliminado") { deleteBaby(b) } }
                editingBaby = null
            },
        )
    }
}

@Composable
private fun BabyDialog(
    baby: BabyEntity?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, Int) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(baby?.name ?: "") }
    var birth by remember { mutableLongStateOf(baby?.birthDate ?: System.currentTimeMillis()) }
    var sex by remember { mutableStateOf(baby?.sex ?: "F") }
    var color by remember { mutableIntStateOf(baby?.colorIndex ?: 1) }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (baby == null) "Nuevo bebé" else "Editar bebé") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                DateTimeButton(birth, { birth = it }, Modifier.fillMaxWidth(), dateOnly = true)
                ChoiceRow(listOf("F" to "Niña", "M" to "Niño"), sex, { sex = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BabyColors.forEachIndexed { i, c ->
                        Surface(
                            onClick = { color = i },
                            shape = CircleShape,
                            color = c,
                            border = if (color == i) androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                            modifier = Modifier.size(32.dp),
                        ) {}
                    }
                }
                if (baby != null && canDelete) {
                    TextButton(onClick = { if (confirm) onDelete() else confirm = true }) {
                        Text(if (confirm) "Toca otra vez para eliminar" else "Eliminar bebé", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, birth, sex, color) }, enabled = name.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
