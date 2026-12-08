package com.ouranos.app.repcount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val clearItem @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

private fun signed(diff: Double, format: (Double) -> String) = (if (diff >= 0) "+" else "−") + format(abs(diff))

private fun decimal(v: String) = v.trim().replace(',', '.').toDoubleOrNull()

// ---------- Onglet Statistiques ----------

@Composable
internal fun StatsTab(onOpenWeight: () -> Unit, onOpenMeasures: () -> Unit, onOpenRecords: () -> Unit, onOpenExercise: (Long?) -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val now = LocalDate.now()
    val thisMonth = data.workouts.count { val d = it.date.zoned(); d.year == now.year && d.month == now.month }
    val allSets = data.workouts.flatMap { w -> w.entries.flatMap { it.sets } }
    val volume = allSets.sumOf { (it.weightValue ?: 0.0) * (it.repsValue ?: 0) }
    val tracked = data.workouts.flatMap { w -> w.entries.map { it.exerciseId } }.distinct()
        .mapNotNull { id ->
            data.exercise(id)?.let { ex ->
                if (ex.cardio) RepCountStore.runHistory(id).takeIf { it.isNotEmpty() }?.let { runs ->
                    Triple(ex, runs.last().date, "Plus longue ${km(runs.maxOf { it.km })} · Meilleure allure ${pace(runs.minOf { it.pace })}")
                }
                else RepCountStore.history(id).takeIf { it.isNotEmpty() }?.let { h ->
                    Triple(ex, h.last().date, "Record ${kg(h.maxOf { it.weight })} · Dernière ${kg(h.last().weight)}")
                }
            }
        }
        .sortedByDescending { it.second }
    val weights = remember(data) { RepCountStore.weightHistory() }
    val fats = remember(data) { RepCountStore.fatHistory() }
    val records = remember(data) { RepCountStore.records() }
    val activeMeasures = data.measures.filter { it.active }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            StatLink(
                Icons.Filled.FitnessCenter, "Statistiques par exercice",
                if (tracked.isEmpty()) "Choisis un exercice ou ton footing pour voir ses chiffres"
                else "Séances, poids max, dernier poids, total soulevé…",
                { onOpenExercise(null) },
            )
        }
        item {
            StatLink(
                Icons.Filled.MonitorWeight, "Poids corporel",
                buildString {
                    append(weights.lastOrNull()?.let { "Actuel ${kg(it.weight)}" } ?: "Aucune pesée")
                    fats.lastOrNull()?.let { append(" · Masse grasse ${pct(it.weight)}") }
                    if (weights.size > 1) append(" · ${signed(weights.last().weight - weights.first().weight, ::kg)}")
                },
                onOpenWeight,
            )
        }
        item {
            StatLink(
                Icons.Filled.Straighten, "Mensurations",
                if (activeMeasures.isEmpty()) "Choisis ce que tu veux mesurer"
                else activeMeasures.joinToString(" · ") { m ->
                    m.name + (RepCountStore.measureHistory(m.id).lastOrNull()?.let { " ${cm(it.weight)}" } ?: "")
                },
                onOpenMeasures,
            )
        }
        item {
            StatLink(
                Icons.Filled.EmojiEvents, "Records personnels",
                if (records.isEmpty()) "Tes records apparaîtront après tes premières séances"
                else "${records.size} exercice${if (records.size > 1) "s" else ""} avec un record",
                onOpenRecords,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Séances", "${data.workouts.size}", Modifier.weight(1f))
                StatTile("Ce mois-ci", "$thisMonth", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Séries", "${allSets.size}", Modifier.weight(1f))
                StatTile("Volume soulevé", if (volume >= 1000) "%.1f t".format(Locale.FRENCH, volume / 1000) else kg(volume), Modifier.weight(1f))
            }
        }
        item {
            Text("Progression par exercice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
        if (tracked.isEmpty()) item { Text("Les exercices avec un poids enregistré apparaîtront ici.", style = MaterialTheme.typography.bodyMedium) }
        items(tracked, key = { it.first.id }) { (ex, _, summary) ->
            Card(Modifier.fillMaxWidth().clickable { onOpenExercise(ex.id) }) {
                ListItem(
                    colors = clearItem,
                    headlineContent = { Text(ex.name) },
                    supportingContent = { Text(summary) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Voir les statistiques") },
                )
            }
        }
    }
}

@Composable
private fun StatLink(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        ListItem(
            colors = clearItem,
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
            supportingContent = { Text(subtitle, maxLines = 2) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPage(title: String, onBack: () -> Unit, onAdd: (() -> Unit)?, addLabel: String = "Ajouter", content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = { if (onAdd != null) IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = addLabel) } },
            )
        },
        content = content,
    )
}

// ---------- Poids ----------

@Composable
internal fun WeightScreen(onBack: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val weights = remember(data) { RepCountStore.weightHistory() }
    val rows = remember(data) { RepCountStore.weightRows() }
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Long?>(null) }
    SubPage("Poids corporel", onBack, onAdd = { adding = true }, addLabel = "Ajouter une pesée") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    LineChart(
                        points = weights, title = "Poids (kg)",
                        empty = "Appuie sur + pour noter ton poids, ou note-le dans une séance.",
                        format = ::kg,
                        footer = { p -> "Évolution : ${signed(p.last().weight - p.first().weight, ::kg)} sur ${p.size} pesée${if (p.size > 1) "s" else ""}" },
                        modifier = Modifier.padding(16.dp),
                    )
                }
                Text("Pesées", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                if (rows.isEmpty()) Text("Aucune pesée pour l'instant.", style = MaterialTheme.typography.bodyMedium)
            }
            items(rows, key = { "${it.bodyId}-${it.workoutId}" }) { r ->
                val older = rows.getOrNull(rows.indexOf(r) + 1)?.weight
                ListItem(
                    colors = clearItem,
                    headlineContent = { Text(listOfNotNull(r.weight?.let { kg(it) }, r.fat?.let { "${pct(it)} MG" }).joinToString(" · ")) },
                    supportingContent = {
                        Text(shortDate.format(r.date.zoned()) + (r.workoutName?.let { " · noté dans « $it »" } ?: ""))
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.weight != null && older != null) {
                                Text(signed(r.weight - older, ::kg), style = MaterialTheme.typography.labelMedium)
                            }
                            if (r.bodyId != null) IconButton(onClick = { toDelete = r.bodyId }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer") }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
    if (adding) {
        ValueDialog(
            title = "Nouvelle pesée",
            fields = listOf(Field("Poids", "kg", required = true), Field("Masse grasse (facultatif)", "%")),
            onDismiss = { adding = false },
            onSave = { date, v -> RepCountStore.addBodyEntry(date, v[0], v[1]); adding = false },
        )
    }
    toDelete?.let { id ->
        ConfirmDelete("Supprimer cette pesée ?", onDismiss = { toDelete = null }) { RepCountStore.deleteBodyEntry(id); toDelete = null }
    }
}

// ---------- Mensurations ----------

@Composable
internal fun MeasuresScreen(onBack: () -> Unit, onChoose: () -> Unit, onOpen: (Long) -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val active = data.measures.filter { it.active }
    SubPage("Mensurations", onBack, onAdd = onChoose, addLabel = "Choisir quoi mesurer") { padding ->
        if (active.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Empty("Aucune mensuration suivie.\nAppuie sur + en haut pour choisir quoi mesurer.")
            }
            return@SubPage
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(active, key = { it.id }) { m ->
                val hist = RepCountStore.measureHistory(m.id)
                Card(Modifier.fillMaxWidth().clickable { onOpen(m.id) }) {
                    ListItem(
                        colors = clearItem,
                        headlineContent = { Text(m.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                when {
                                    hist.isEmpty() -> "Aucune mesure : appuie pour en ajouter une"
                                    hist.size == 1 -> "${cm(hist.last().weight)} le ${shortDate.format(hist.last().date.zoned())}"
                                    else -> "${cm(hist.last().weight)} · ${signed(hist.last().weight - hist.first().weight, ::cm)} depuis le début"
                                },
                            )
                        },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MeasureChooserScreen(onBack: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val custom = data.measures.filter { m -> PRESET_MEASURES.none { it.equals(m.name, ignoreCase = true) } }
    val names = PRESET_MEASURES + custom.map { it.name }
    var newName by rememberSaveable { mutableStateOf("") }
    SubPage("Que veux-tu mesurer ?", onBack, onAdd = null) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(8.dp, 8.dp, 8.dp, 32.dp)) {
            item {
                Text(
                    "Coche les mensurations à suivre. Décocher les masque sans effacer les mesures déjà notées.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp),
                )
            }
            items(names, key = { it }) { name ->
                val on = data.measures.any { it.name.equals(name, ignoreCase = true) && it.active }
                ListItem(
                    colors = clearItem,
                    modifier = Modifier.clickable { RepCountStore.setMeasureTracked(name, !on) },
                    headlineContent = { Text(name) },
                    trailingContent = { Checkbox(checked = on, onCheckedChange = { RepCountStore.setMeasureTracked(name, it) }) },
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(40) },
                        label = { Text("Autre mensuration") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(enabled = newName.isNotBlank(), onClick = { RepCountStore.setMeasureTracked(newName, true); newName = "" }) {
                        Text("Ajouter")
                    }
                }
            }
        }
    }
}

@Composable
internal fun MeasureScreen(typeId: Long, onBack: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val type = data.measures.find { it.id == typeId } ?: return
    val hist = remember(data) { RepCountStore.measureHistory(typeId) }
    val rows = data.measureEntries.filter { it.typeId == typeId }.sortedByDescending { it.date }
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Long?>(null) }
    SubPage(type.name, onBack, onAdd = { adding = true }, addLabel = "Ajouter une mesure") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    LineChart(
                        points = hist, title = "${type.name} (cm)",
                        empty = "Appuie sur + pour noter ta première mesure.",
                        format = ::cm,
                        footer = { p -> "Évolution : ${signed(p.last().weight - p.first().weight, ::cm)} sur ${p.size} mesure${if (p.size > 1) "s" else ""}" },
                        modifier = Modifier.padding(16.dp),
                    )
                }
                Text("Mesures", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                if (rows.isEmpty()) Text("Aucune mesure pour l'instant.", style = MaterialTheme.typography.bodyMedium)
            }
            items(rows, key = { it.id }) { e ->
                val older = rows.getOrNull(rows.indexOf(e) + 1)?.value
                ListItem(
                    colors = clearItem,
                    headlineContent = { Text(cm(e.value)) },
                    supportingContent = { Text(shortDate.format(e.date.zoned())) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (older != null) Text(signed(e.value - older, ::cm), style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = { toDelete = e.id }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer") }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
    if (adding) {
        ValueDialog(
            title = type.name,
            fields = listOf(Field("Mesure", "cm", required = true)),
            onDismiss = { adding = false },
            onSave = { date, v -> v[0]?.let { RepCountStore.addMeasureEntry(typeId, date, it) }; adding = false },
        )
    }
    toDelete?.let { id ->
        ConfirmDelete("Supprimer cette mesure ?", onDismiss = { toDelete = null }) { RepCountStore.deleteMeasureEntry(id); toDelete = null }
    }
}

// ---------- Records personnels ----------

@Composable
internal fun RecordsScreen(onBack: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val records = remember(data) { RepCountStore.records() }
    var detail by remember { mutableStateOf<ExerciseRecord?>(null) }
    SubPage("Records personnels", onBack, onAdd = null) { padding ->
        if (records.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                Empty("Aucun record pour l'instant.\nNote tes séries (répétitions et poids) dans une séance pour les voir ici.")
            }
            return@SubPage
        }
        val byCategory = records.groupBy { it.exercise.categoryId }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            data.categories.filter { it.id in byCategory }.forEach { cat ->
                item(key = "cat${cat.id}") {
                    Text(cat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                }
                items(byCategory.getValue(cat.id), key = { it.exercise.id }) { r ->
                    Card(Modifier.fillMaxWidth().clickable { detail = r }) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.exercise.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(6.dp))
                            if (r.exercise.cardio) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RecordCell("Plus longue", r.longestRun?.let { km(it.km) } ?: "—", Modifier.weight(1f))
                                RecordCell("Meilleure allure", r.fastestRun?.let { pace(it.pace) } ?: "—", Modifier.weight(1f))
                                RecordCell("Plus long temps", r.longestTime?.let { duration(it.seconds) } ?: "—", Modifier.weight(1f))
                            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RecordCell("Charge max", r.maxWeight?.let { w -> kg(w) + (r.maxWeightReps?.let { " × $it" } ?: "") } ?: "—", Modifier.weight(1f))
                                RecordCell("1RM estimé", r.best1Rm?.let { kg(round1(it)) } ?: "—", Modifier.weight(1f))
                                RecordCell("Reps max", r.maxReps?.toString() ?: "—", Modifier.weight(1f))
                            }
                            r.fastestRun?.let {
                                Text("Meilleure allure le ${shortDate.format(it.date.zoned())} (${km(it.km)} en ${duration(it.seconds)})", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                            }
                            r.maxWeightDate?.let {
                                Text("Charge max le ${shortDate.format(it.zoned())}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    detail?.let { r ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(r.exercise.name) },
            text = {
                if (r.exercise.cardio) Column {
                    Text("${r.runs.size} course${if (r.runs.size > 1) "s" else ""} · ${km(r.runs.sumOf { it.km })} au total", style = MaterialTheme.typography.bodyMedium)
                    r.longestRun?.let { Text("Plus longue : ${km(it.km)} le ${shortDate.format(it.date.zoned())}", style = MaterialTheme.typography.bodyMedium) }
                    r.fastestRun?.let { Text("Meilleure allure : ${pace(it.pace)} le ${shortDate.format(it.date.zoned())}", style = MaterialTheme.typography.bodyMedium) }
                    r.longestTime?.let { Text("Plus long temps : ${duration(it.seconds)} le ${shortDate.format(it.date.zoned())}", style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(12.dp))
                    RunCharts(r.runs)
                } else LazyColumn {
                    item {
                        r.bestSetVolume?.let { Text("Meilleure série (poids × reps) : ${kg(round1(it))}", style = MaterialTheme.typography.bodyMedium) }
                        r.best1Rm?.let { Text("1RM estimé (Epley) : ${kg(round1(it))}", style = MaterialTheme.typography.bodyMedium) }
                        if (r.repRecords.isNotEmpty()) {
                            Text("Meilleure charge par nombre de répétitions", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        }
                    }
                    items(r.repRecords.entries.toList(), key = { it.key }) { (reps, best) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text("$reps rep${if (reps > 1) "s" else ""}", modifier = Modifier.width(64.dp), fontWeight = FontWeight.SemiBold)
                            Text(kg(best.first), modifier = Modifier.weight(1f))
                            Text(shortDate.format(best.second.zoned()), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    item {
                        Spacer(Modifier.height(12.dp))
                        WeightChart(RepCountStore.history(r.exercise.id))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Fermer") } },
        )
    }
}

private fun round1(v: Double) = (v * 10).roundToInt() / 10.0

@Composable
private fun RecordCell(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

// ---------- Nutrition ----------

private data class Activity(val label: String, val detail: String, val factor: Double)

private val ACTIVITIES = listOf(
    Activity("Sédentaire", "Peu ou pas de sport, travail assis", 1.2),
    Activity("Légèrement actif", "Sport 1 à 3 fois par semaine", 1.375),
    Activity("Modérément actif", "Sport 3 à 5 fois par semaine", 1.55),
    Activity("Très actif", "Sport 6 à 7 fois par semaine", 1.725),
    Activity("Extrêmement actif", "Sport intense tous les jours ou travail physique", 1.9),
)

@Composable
internal fun NutritionTab() {
    val data by RepCountStore.state.collectAsState()
    val p = data.profile
    val lastWeight = remember(data) { RepCountStore.weightHistory().lastOrNull()?.weight }
    val lastFat = remember(data) { RepCountStore.fatHistory().lastOrNull()?.weight }
    val weight = decimal(p.weight) ?: lastWeight
    val height = decimal(p.height)
    val age = p.age.trim().toIntOrNull()
    val activity = ACTIVITIES[p.activity.coerceIn(ACTIVITIES.indices)]
    // Mifflin-St Jeor : 10 × poids + 6,25 × taille − 5 × âge + 5 (homme) ou − 161 (femme).
    val bmr = if (weight != null && height != null && age != null && p.sex in setOf("H", "F"))
        10 * weight + 6.25 * height - 5 * age + (if (p.sex == "H") 5 else -161) else null
    // Katch-McArdle, si la masse grasse est connue : 370 + 21,6 × masse maigre.
    val katch = if (weight != null && lastFat != null) 370 + 21.6 * weight * (1 - lastFat / 100) else null
    val decimalKeys = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    fun kcal(v: Double) = "%,d kcal".format(Locale.FRENCH, v.roundToInt())

    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ton profil", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = p.sex == "H", onClick = { RepCountStore.updateProfile { it.copy(sex = "H") } }, label = { Text("Homme") })
                        FilterChip(selected = p.sex == "F", onClick = { RepCountStore.updateProfile { it.copy(sex = "F") } }, label = { Text("Femme") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = p.age, onValueChange = { v -> RepCountStore.updateProfile { it.copy(age = v.filter(Char::isDigit).take(3)) } },
                            label = { Text("Âge") }, suffix = { Text("ans") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        OutlinedTextField(
                            value = p.height, onValueChange = { v -> RepCountStore.updateProfile { it.copy(height = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5)) } },
                            label = { Text("Taille") }, suffix = { Text("cm") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = decimalKeys,
                        )
                    }
                    OutlinedTextField(
                        value = p.weight, onValueChange = { v -> RepCountStore.updateProfile { it.copy(weight = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6)) } },
                        label = { Text("Poids") }, suffix = { Text("kg") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = decimalKeys,
                        placeholder = { lastWeight?.let { Text(kg(it).removeSuffix(" kg")) } },
                        supportingText = { Text(if (lastWeight != null) "Laisse vide pour utiliser ta dernière pesée (${kg(lastWeight)})" else "Ou ajoute une pesée dans Statistiques") },
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text("Niveau d'activité", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp))
                    ACTIVITIES.forEachIndexed { i, a ->
                        ListItem(
                            colors = clearItem,
                            modifier = Modifier.clickable { RepCountStore.updateProfile { it.copy(activity = i) } },
                            leadingContent = { RadioButton(selected = p.activity == i, onClick = { RepCountStore.updateProfile { it.copy(activity = i) } }) },
                            headlineContent = { Text(a.label) },
                            supportingContent = { Text("${a.detail} · × ${"%.3f".format(Locale.FRENCH, a.factor).trimEnd('0')}") },
                        )
                    }
                }
            }
        }
        item {
            if (bmr == null) {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "Renseigne ton sexe, ton âge, ta taille et ton poids pour calculer ton métabolisme de base.",
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                val tdee = bmr * activity.factor
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Métabolisme de base", kcal(bmr), Modifier.weight(1f))
                        StatTile("Dépense par jour", kcal(tdee), Modifier.weight(1f))
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Objectifs caloriques", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Perte de poids : ${kcal(tdee - 500)} par jour")
                            Text("Maintien : ${kcal(tdee)} par jour")
                            Text("Prise de masse : ${kcal(tdee + 300)} par jour")
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Métabolisme de base : formule de Mifflin-St Jeor. Dépense par jour : métabolisme × ${activity.label.lowercase()}." +
                                    (katch?.let { " Avec ta masse grasse (${pct(lastFat!!)}), la formule de Katch-McArdle donne ${kcal(it)}." } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------- Boîtes de dialogue communes ----------

private data class Field(val label: String, val unit: String, val required: Boolean = false)

/** Saisie d'une ou plusieurs valeurs, avec une date modifiable (aujourd'hui par défaut). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ValueDialog(title: String, fields: List<Field>, onDismiss: () -> Unit, onSave: (Long, List<Double?>) -> Unit) {
    var texts by remember { mutableStateOf(List(fields.size) { "" }) }
    var day by remember { mutableLongStateOf(LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()) }
    var pickDate by remember { mutableStateOf(false) }
    val values = texts.map { decimal(it) }
    val ok = fields.indices.all { !fields[it].required || values[it] != null }
    val localDay = Instant.ofEpochMilli(day).atZone(ZoneOffset.UTC).toLocalDate()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(longDate.format(localDay).replaceFirstChar { it.uppercase() })
                }
                fields.forEachIndexed { i, f ->
                    OutlinedTextField(
                        value = texts[i],
                        onValueChange = { v -> texts = texts.toMutableList().also { it[i] = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6) } },
                        label = { Text(f.label) }, suffix = { Text(f.unit) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                // Aujourd'hui : l'heure actuelle ; un autre jour : midi, pour garder l'ordre chronologique.
                val time = if (localDay == LocalDate.now()) LocalTime.now() else LocalTime.NOON
                onSave(localDay.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), values)
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { day = it }; pickDate = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun ConfirmDelete(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

// ---------- Statistiques d'un exercice ----------

/** Une séance où l'exercice a été fait, avec ses séries remplies. */
private data class Session(val workoutId: Long, val date: Long, val workoutName: String, val sets: List<SetRec>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseStatsScreen(initialId: Long?, onBack: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    // Exercices déjà faits au moins une fois, du plus récent au plus ancien.
    val done = remember(data) {
        data.workouts.sortedByDescending { it.date }
            .flatMap { w -> w.entries.filter { e -> e.sets.any { !it.isBlank } }.map { it.exerciseId } }
            .distinct().mapNotNull { data.exercise(it) }
    }
    var selected by rememberSaveable { mutableStateOf(initialId ?: done.firstOrNull()?.id ?: -1L) }
    var menu by remember { mutableStateOf(false) }
    val ex = data.exercise(selected)
    val sessions = remember(data, selected) {
        data.workouts.mapNotNull { w ->
            val sets = w.entries.filter { it.exerciseId == selected }.flatMap { it.sets }.filter { !it.isBlank }
            if (sets.isEmpty()) null else Session(w.id, w.date, w.name.ifBlank { "Séance" }, sets)
        }.sortedByDescending { it.date }
    }
    SubPage("Statistiques par exercice", onBack, onAdd = null) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                androidx.compose.material3.ExposedDropdownMenuBox(expanded = menu, onExpandedChange = { menu = it }) {
                    OutlinedTextField(
                        value = ex?.name ?: "", onValueChange = {}, readOnly = true,
                        label = { Text("Exercice") },
                        placeholder = { Text(if (done.isEmpty()) "Aucun exercice fait pour l'instant" else "Choisir un exercice") },
                        trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = menu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        done.forEach { e ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(e.name + (data.category(e.categoryId)?.let { " · ${it.name}" } ?: "")) },
                                onClick = { selected = e.id; menu = false },
                            )
                        }
                    }
                }
            }
            if (ex == null || sessions.isEmpty()) {
                item { Text("Choisis un exercice déjà noté dans une séance pour voir ses statistiques.", style = MaterialTheme.typography.bodyMedium) }
                return@LazyColumn
            }
            val count = "${sessions.size}"
            val countLabel = "Entraînement${if (sessions.size > 1) "s" else ""}"
            if (ex.cardio) {
                val runs = RepCountStore.runHistory(ex.id)
                val totalKm = runs.sumOf { it.km }
                val totalSec = runs.sumOf { it.seconds }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile(countLabel, count, Modifier.weight(1f))
                        StatTile("Distance totale", km(totalKm), Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Plus longue", runs.maxByOrNull { it.km }?.let { km(it.km) } ?: "—", Modifier.weight(1f))
                        StatTile("Dernière", runs.lastOrNull()?.let { km(it.km) } ?: "—", Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Meilleure allure", runs.minByOrNull { it.pace }?.let { pace(it.pace) } ?: "—", Modifier.weight(1f))
                        StatTile("Allure moyenne", if (totalKm > 0) pace(totalSec / totalKm) else "—", Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Temps total", if (totalSec > 0) duration(totalSec) else "—", Modifier.weight(1f))
                        StatTile("Dernière allure", runs.lastOrNull()?.let { pace(it.pace) } ?: "—", Modifier.weight(1f))
                    }
                }
                item { Card(Modifier.fillMaxWidth()) { RunCharts(runs, Modifier.padding(16.dp).height(520.dp)) } }
            } else {
                val all = sessions.flatMap { it.sets }
                val heaviest = all.mapNotNull { it.weightValue }.maxOrNull()
                val last = sessions.first().sets.mapNotNull { it.weightValue }.maxOrNull()
                val total = all.sumOf { (it.weightValue ?: 0.0) * (it.repsValue ?: 0) }
                val reps = all.sumOf { it.repsValue ?: 0 }
                val best1 = all.mapNotNull { s ->
                    val w = s.weightValue; val r = s.repsValue
                    if (w != null && r != null && r > 0 && w > 0) (if (r == 1) w else w * (1 + r / 30.0)) else null
                }.maxOrNull()
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile(countLabel, count, Modifier.weight(1f))
                        StatTile("Poids le plus lourd", heaviest?.let { kg(it) } ?: "—", Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Dernier poids", last?.let { kg(it) } ?: "—", Modifier.weight(1f))
                        StatTile("Poids total soulevé", if (total >= 1000) "%.1f t".format(Locale.FRENCH, total / 1000) else kg(total), Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Séries · Répétitions", "${all.size} · $reps", Modifier.weight(1f))
                        StatTile("1RM estimé", best1?.let { kg(round1(it)) } ?: "—", Modifier.weight(1f))
                    }
                }
                item { Card(Modifier.fillMaxWidth()) { WeightChart(RepCountStore.history(ex.id), Modifier.padding(16.dp)) } }
            }
            item {
                Text("Historique", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            }
            items(sessions, key = { it.workoutId }) { s ->
                ListItem(
                    colors = clearItem,
                    headlineContent = { Text("${shortDate.format(s.date.zoned())} · ${s.workoutName}") },
                    supportingContent = {
                        Text(
                            s.sets.joinToString("  ") { set ->
                                if (ex.cardio) listOfNotNull(
                                    set.distanceValue?.let { km(it) }, set.durationSeconds?.let { duration(it) }, set.paceSeconds?.let { pace(it) },
                                ).joinToString(" · ")
                                else listOfNotNull(set.repsValue?.toString(), set.weightValue?.let { kg(it) }).joinToString(" × ")
                            },
                        )
                    },
                )
                HorizontalDivider()
            }
        }
    }
}
