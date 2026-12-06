package com.ouranos.app.ira

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

private data class Field(val key: String, val label: String, val unit: String)

private val bloodFields = listOf(
    Field("pCreat", "Créatinine", "µmol/L"),
    Field("pUree", "Urée", "mmol/L"),
    Field("pNa", "Sodium", "mmol/L"),
    Field("pK", "Potassium", "mmol/L"),
    Field("pHco3", "Bicarbonate", "mmol/L"),
)
private val urineFields = listOf(
    Field("uCreat", "Créatinine", "mmol/L"),
    Field("uUree", "Urée", "mmol/L"),
    Field("uNa", "Sodium", "mmol/L"),
    Field("uK", "Potassium", "mmol/L"),
)

/** Les valeurs saisies restent en mémoire tant que l'appli est ouverte, même en changeant de page. */
private object IraValues {
    val values = mutableStateMapOf<String, String>()
    fun number(key: String): Double? = values[key]?.trim()?.replace(',', '.')?.toDoubleOrNull()
    fun inputs() = IraInputs(
        number("pCreat"), number("pUree"), number("pNa"), number("pK"), number("pHco3"),
        number("uCreat"), number("uUree"), number("uNa"), number("uK"),
    )
}

private val FunctionalColor = Color(0xFF7FD8A6)
private val OrganicColor = Color(0xFFFF9E8A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IraModule(onExit: () -> Unit) {
    var showReport by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showReport) { showReport = false }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showReport) "IRA · Rapport" else "IRA") },
                navigationIcon = {
                    IconButton(onClick = { if (showReport) showReport = false else onExit() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
            )
        },
    ) { padding ->
        if (showReport) {
            IraReport(Modifier.padding(padding), onClose = { showReport = false })
        } else {
            IraForm(Modifier.padding(padding), onValidate = { showReport = true })
        }
    }
}

@Composable
private fun IraForm(modifier: Modifier, onValidate: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section("Ionogramme sanguin", bloodFields)
        Spacer(Modifier.height(4.dp))
        Section("Ionogramme urinaire", urineFields)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onValidate, modifier = Modifier.fillMaxWidth()) { Text("Valider") }
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset") }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text("Effacer toutes les valeurs ?") },
            confirmButton = { TextButton(onClick = { IraValues.values.clear(); confirmReset = false }) { Text("Effacer") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun Section(title: String, fields: List<Field>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            fields.forEach { f ->
                OutlinedTextField(
                    value = IraValues.values[f.key] ?: "",
                    onValueChange = { v -> IraValues.values[f.key] = v.filter { it.isDigit() || it == ',' || it == '.' }.take(8) },
                    label = { Text(f.label) },
                    suffix = { Text(f.unit) },
                    singleLine = true,
                    isError = !(IraValues.values[f.key].isNullOrBlank()) && IraValues.number(f.key) == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun format(v: Double): String = when {
    v >= 100 -> String.format(Locale.FRENCH, "%.0f", v)
    v >= 10 -> String.format(Locale.FRENCH, "%.1f", v)
    else -> String.format(Locale.FRENCH, "%.2f", v)
}

@Composable
private fun IraReport(modifier: Modifier, onClose: () -> Unit) {
    val inputs = IraValues.inputs()
    val results = IraCalc.compute(inputs)
    val functional = results.count { it.verdict == Verdict.FONCTIONNELLE }
    val organic = results.count { it.verdict == Verdict.ORGANIQUE }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Synthèse", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("$functional indice${if (functional > 1) "s" else ""} en faveur d'une IRA fonctionnelle", color = FunctionalColor)
                Text("$organic indice${if (organic > 1) "s" else ""} en faveur d'une IRA organique", color = OrganicColor)
                val missing = results.count { it.value == null }
                if (missing > 0) Text("$missing indice${if (missing > 1) "s" else ""} non calculable${if (missing > 1) "s" else ""} (données manquantes)")
                inputs.pHco3?.let { Text("Bicarbonate plasmatique : ${format(it)} mmol/L") }
            }
        }
        results.forEach { r ->
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(
                            r.value?.let { format(it) + if (r.unit.isNotEmpty()) " ${r.unit}" else "" } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(r.formula, style = MaterialTheme.typography.bodySmall)
                    Text("Seuil : ${r.threshold}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    when (r.verdict) {
                        Verdict.FONCTIONNELLE -> Text("IRA fonctionnelle", color = FunctionalColor, fontWeight = FontWeight.SemiBold)
                        Verdict.ORGANIQUE -> Text("IRA organique", color = OrganicColor, fontWeight = FontWeight.SemiBold)
                        null -> Text("Données manquantes", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Text(
            "Aide au calcul : à interpréter avec le contexte clinique.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Fermer") }
    }
}
