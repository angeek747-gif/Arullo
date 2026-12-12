package com.arrullo.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arrullo.app.ui.AppViewModel
import com.arrullo.app.ui.components.ChoiceRow
import com.arrullo.app.ui.components.DateTimeButton
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("🌙", style = MaterialTheme.typography.displayMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text("Arrullo", style = MaterialTheme.typography.displaySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(
            "Anota tomas, sueño y pañales en un toque, incluso de madrugada y sin internet.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Empezar") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Tengo un código") })
        }
        if (tab == 0) CreateFamilyForm(vm) else JoinFamilyForm(vm)
    }
}

@Composable
private fun CreateFamilyForm(vm: AppViewModel) {
    var myName by remember { mutableStateOf("") }
    var babyName by remember { mutableStateOf("") }
    var birth by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var sex by remember { mutableStateOf("F") }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(myName, { myName = it }, label = { Text("Tu nombre (mamá, papá, abuela…)") },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(babyName, { babyName = it }, label = { Text("Nombre del bebé") },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth())
        Text("Fecha de nacimiento", style = MaterialTheme.typography.labelLarge)
        DateTimeButton(birth, { birth = it }, Modifier.fillMaxWidth(), dateOnly = true)
        Text("Para las curvas de crecimiento de la OMS", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(listOf("F" to "Niña", "M" to "Niño"), sex, { sex = it })
        Button(
            onClick = { vm.act { createFamily(myName, babyName, birth, sex) } },
            enabled = myName.isNotBlank() && babyName.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Empezar a anotar") }
    }
}

@Composable
internal fun JoinFamilyForm(vm: AppViewModel, onJoined: () -> Unit = {}) {
    var myName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Pídele a quien creó la familia el código de 6 letras (está en Familia). " +
                "Ten Arrullo abierto en ese teléfono mientras te unes: funciona por Wi-Fi o por internet.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(myName, { myName = it }, label = { Text("Tu nombre") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            code, { code = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6) },
            label = { Text("Código familiar") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        val familyId = vm.sync.joinWithCode(code)
                        vm.repo.completeJoin(familyId, code, myName)
                        onJoined()
                    } catch (e: Exception) {
                        error = e.message ?: "No se pudo unir. Revisa tu conexión."
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy && myName.isNotBlank() && code.length == 6 && vm.sync.isConfigured,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.height(24.dp)) else Text("Unirme a la familia")
        }
        if (busy) {
            Text(
                "Buscando el otro teléfono… (hasta 1 minuto)",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
