package com.ouranos.app.calc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private val NormalColor = Color(0xFF7FD8A6)
private val HighColor = Color(0xFFFF9E8A)
private val LowColor = Color(0xFF8EC5FF)

/** Mémoire de chaque calculateur : valeurs, options cochées et dernier résultat (gardés tant que l'appli est ouverte). */
private class CalcMemory {
    val values: SnapshotStateMap<String, String> = mutableStateMapOf()
    var selected by mutableStateOf<Set<String>?>(null)
    var outcome by mutableStateOf<CalcOutcome?>(null)
}

private val memories = mutableMapOf<String, CalcMemory>()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalcScreen(spec: CalcSpec, onExit: () -> Unit) {
    val mem = remember(spec.title) { memories.getOrPut(spec.title) { CalcMemory() } }
    LaunchedEffect(spec.title) { if (mem.selected == null) mem.selected = spec.defaultOptions }
    val selected = mem.selected ?: spec.defaultOptions
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(spec.title) },
                navigationIcon = {
                    IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (spec.options.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(spec.optionsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            spec.options.forEach { o ->
                                FilterChip(
                                    selected = o.key in selected,
                                    onClick = {
                                        mem.selected = when {
                                            spec.singleOption -> setOf(o.key)
                                            o.key in selected -> selected - o.key
                                            else -> selected + o.key
                                        }
                                        mem.outcome = null
                                    },
                                    label = { Text(o.label) },
                                )
                            }
                        }
                    }
                }
            }
            spec.sections.forEach { section ->
                val fields = section.fields.filter { it.option == null || it.option in selected }
                if (fields.isEmpty()) return@forEach
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        fields.forEach { f ->
                            val raw = mem.values[f.key] ?: ""
                            OutlinedTextField(
                                value = raw,
                                onValueChange = { v ->
                                    mem.values[f.key] = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' }.take(8)
                                },
                                label = { Text(f.label) },
                                suffix = { Text(f.unit) },
                                singleLine = true,
                                isError = raw.isNotBlank() && Values(mem.values)[f.key] == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { mem.outcome = spec.compute(Values(mem.values.toMap()), selected) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Calculer") }
            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset") }

            when (val o = mem.outcome) {
                null -> Unit
                is CalcOutcome.Missing -> Card(Modifier.fillMaxWidth()) {
                    Text(o.message, modifier = Modifier.padding(16.dp), color = HighColor)
                }
                is CalcOutcome.Ok -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Résultat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        o.lines.forEachIndexed { i, line ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp)) else Spacer(Modifier.height(8.dp))
                            ResultLine(line)
                        }
                    }
                }
            }
            spec.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text("Aide au calcul : à interpréter avec le contexte clinique.", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text("Effacer toutes les valeurs ?") },
            confirmButton = {
                TextButton(onClick = { mem.values.clear(); mem.outcome = null; confirmReset = false }) { Text("Effacer") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun ResultLine(line: CalcLine) {
    val color = when (line.tone) {
        Tone.NORMAL -> NormalColor
        Tone.HIGH -> HighColor
        Tone.LOW -> LowColor
        Tone.INFO -> MaterialTheme.colorScheme.onSurface
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(line.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(line.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
    line.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}
