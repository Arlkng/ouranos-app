package com.ouranos.app.conversion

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
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Facteur glycémie : 1 mmol/L de glucose = 0,18 g/L (masse molaire 180 g/mol). */
private const val GLUCOSE_G_PER_MMOL = 0.18

/** Valeurs gardées tant que l'appli est ouverte. */
private object ConversionMemory {
    var glyMmol by mutableStateOf("")
    var glyGl by mutableStateOf("")
    var category by mutableIntStateOf(0)
    var from by mutableIntStateOf(1)
    var to by mutableIntStateOf(2)
    var value by mutableStateOf("")
}

private val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private fun clean(v: String) = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' }.take(12)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversionModule(onExit: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Conversion") },
                navigationIcon = {
                    IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlycemiaCard()
            UnitConverterCard()
        }
    }
}

@Composable
private fun GlycemiaCard() {
    val m = ConversionMemory
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Glycémie", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = m.glyMmol,
                onValueChange = { v ->
                    m.glyMmol = clean(v)
                    m.glyGl = parse(m.glyMmol)?.let { pretty(it * GLUCOSE_G_PER_MMOL) } ?: ""
                },
                label = { Text("Glycémie") },
                suffix = { Text("mmol/L") },
                singleLine = true,
                keyboardOptions = numberKeyboard,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = m.glyGl,
                onValueChange = { v ->
                    m.glyGl = clean(v)
                    m.glyMmol = parse(m.glyGl)?.let { pretty(it / GLUCOSE_G_PER_MMOL) } ?: ""
                },
                label = { Text("Glycémie") },
                suffix = { Text("g/L") },
                singleLine = true,
                keyboardOptions = numberKeyboard,
                modifier = Modifier.fillMaxWidth(),
            )
            parse(m.glyGl)?.let { Text("Soit ${pretty(it * 100)} mg/dL", style = MaterialTheme.typography.bodyMedium) }
            Text("Remplis l'un ou l'autre champ. 1 mmol/L = 0,18 g/L.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitConverterCard() {
    val m = ConversionMemory
    val cat = categories[m.category]
    val from = cat.units[m.from.coerceIn(cat.units.indices)]
    val to = cat.units[m.to.coerceIn(cat.units.indices)]
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Convertisseur d'unités", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEachIndexed { i, c ->
                    FilterChip(selected = i == m.category, onClick = {
                        if (i != m.category) {
                            m.category = i
                            m.from = 0
                            m.to = if (categories[i].units.size > 1) 1 else 0
                        }
                    }, label = { Text(c.name) })
                }
            }
            Spacer(Modifier.height(4.dp))
            UnitChips("De", cat, m.from) { m.from = it }
            OutlinedTextField(
                value = m.value,
                onValueChange = { m.value = clean(it) },
                label = { Text("Valeur") },
                suffix = { Text(from.label) },
                singleLine = true,
                keyboardOptions = numberKeyboard,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { val f = m.from; m.from = m.to; m.to = f }) {
                    Icon(Icons.Filled.SwapVert, contentDescription = "Inverser")
                }
            }
            UnitChips("Vers", cat, m.to) { m.to = it }
            val result = parse(m.value)?.let { convert(it, from, to) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Résultat", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    result?.let { "${pretty(it)} ${to.label}" } ?: "—",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitChips(title: String, cat: Category, selected: Int, onSelect: (Int) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cat.units.forEachIndexed { i, u ->
            FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(u.label) })
        }
    }
}
