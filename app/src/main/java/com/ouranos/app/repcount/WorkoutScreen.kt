package com.ouranos.app.repcount

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(workoutId: Long, onBack: () -> Unit, onAddExercises: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val w = data.workouts.find { it.id == workoutId } ?: return

    var chartFor by remember { mutableStateOf<Long?>(null) }
    var removeEntry by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var routineMenu by remember { mutableStateOf(false) }
    var noHistory by remember { mutableStateOf<String?>(null) }
    var moreMenu by remember { mutableStateOf(false) }
    var savedRoutine by remember { mutableStateOf<String?>(null) }

    /** Une séance laissée vide est supprimée en sortant. */
    fun leave() {
        val cur = RepCountStore.state.value.workouts.find { it.id == workoutId }
        if (cur != null && cur.name.isBlank() && cur.entries.isEmpty()) RepCountStore.deleteWorkout(workoutId)
        onBack()
    }
    BackHandler { leave() }

    fun edit(change: (Workout) -> Workout) = RepCountStore.updateWorkout(workoutId, change)
    fun editSets(exId: Long, change: (List<SetRec>) -> List<SetRec>) = edit { cur ->
        cur.copy(entries = cur.entries.map { if (it.exerciseId == exId) it.copy(sets = change(it.sets)) else it })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (w.finished) "Modifier la séance" else "Séance du jour") },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus d'options") }
                        if (moreMenu) androidx.compose.material3.DropdownMenu(expanded = true, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Enregistrer comme routine") },
                                enabled = w.entries.isNotEmpty(),
                                onClick = {
                                    moreMenu = false
                                    val name = w.name.trim().ifBlank { "Routine" }
                                    // Même nom qu'une routine existante : on la met à jour au lieu d'en créer une deuxième.
                                    val existing = data.routines.find { it.name.equals(name, ignoreCase = true) }
                                    RepCountStore.saveRoutine(existing?.id, name, w.entries.map { it.exerciseId })
                                    savedRoutine = (if (existing != null) "Routine « $name » mise à jour" else "Routine « $name » créée") +
                                        " avec ${w.entries.size} exercice${if (w.entries.size > 1) "s" else ""}."
                                },
                            )
                            DropdownMenuItem(text = { Text("Supprimer la séance") }, onClick = { moreMenu = false; confirmDelete = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = w.name, onValueChange = { v -> edit { it.copy(name = v) } },
                    label = { Text("Nom de l'entraînement") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { pickDate = true }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(longDate.format(w.date.zoned()).replaceFirstChar { it.uppercase() })
                }
            }
            item {
                OutlinedTextField(
                    value = w.bodyWeight,
                    onValueChange = { v -> edit { it.copy(bodyWeight = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6)) } },
                    label = { Text("Mon poids aujourd'hui (facultatif)") },
                    suffix = { Text("kg") },
                    supportingText = { Text("Suivi dans les statistiques") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                ExposedDropdownMenuBox(expanded = routineMenu, onExpandedChange = { routineMenu = it }) {
                    OutlinedTextField(
                        value = "", onValueChange = {}, readOnly = true,
                        placeholder = { Text(if (data.routines.isEmpty()) "Aucune routine créée" else "Charger une routine") },
                        label = { Text("Routine") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = routineMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = routineMenu, onDismissRequest = { routineMenu = false }) {
                        data.routines.forEach { r ->
                            DropdownMenuItem(text = { Text(r.name.ifBlank { "Routine sans nom" }) }, onClick = {
                                routineMenu = false
                                if (w.name.isBlank()) edit { it.copy(name = r.name) }
                                RepCountStore.addExercisesToWorkout(workoutId, r.exerciseIds)
                            })
                        }
                    }
                }
            }
            items(w.entries, key = { it.exerciseId }) { entry ->
                EntryCard(
                    entry = entry,
                    exerciseName = data.exercise(entry.exerciseId)?.name ?: "Exercice supprimé",
                    category = data.exercise(entry.exerciseId)?.let { data.category(it.categoryId)?.name },
                    onSets = { change -> editSets(entry.exerciseId, change) },
                    onChart = { chartFor = entry.exerciseId },
                    onAutofill = {
                        val last = RepCountStore.lastSets(entry.exerciseId, workoutId)
                        if (last == null) noHistory = data.exercise(entry.exerciseId)?.name ?: "cet exercice"
                        else editSets(entry.exerciseId) { cur ->
                            // Les séries vides reprennent les valeurs de la dernière fois ; les séries déjà remplies restent.
                            (0 until maxOf(cur.size, last.size)).map { i ->
                                val c = cur.getOrNull(i)
                                val l = last.getOrNull(i)
                                when {
                                    c != null && (c.reps.isNotBlank() || c.weight.isNotBlank()) -> c
                                    l != null -> SetRec(l.reps, l.weight, c?.comment.orEmpty())
                                    else -> c ?: SetRec()
                                }
                            }
                        }
                    },
                    onRemove = { removeEntry = entry.exerciseId },
                )
            }
            item {
                OutlinedButton(onClick = onAddExercises, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ajouter un exercice")
                }
            }
            item {
                Button(
                    onClick = { edit { it.copy(finished = true) }; onBack() },
                    enabled = w.name.isNotBlank() || w.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Terminer", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }

    chartFor?.let { WeightChartDialog(it) { chartFor = null } }

    savedRoutine?.let { msg ->
        AlertDialog(
            onDismissRequest = { savedRoutine = null },
            text = { Text(msg + " Tu la retrouves dans l'onglet Routines et dans le menu « Routine » des séances.") },
            confirmButton = { TextButton(onClick = { savedRoutine = null }) { Text("OK") } },
        )
    }

    noHistory?.let { name ->
        AlertDialog(
            onDismissRequest = { noHistory = null },
            text = { Text("Aucune séance précédente avec « $name » pour l'instant.") },
            confirmButton = { TextButton(onClick = { noHistory = null }) { Text("OK") } },
        )
    }

    removeEntry?.let { exId ->
        AlertDialog(
            onDismissRequest = { removeEntry = null },
            text = { Text("Retirer « ${data.exercise(exId)?.name ?: "cet exercice"} » de la séance ?") },
            confirmButton = {
                TextButton(onClick = { edit { cur -> cur.copy(entries = cur.entries.filterNot { it.exerciseId == exId }) }; removeEntry = null }) { Text("Retirer") }
            },
            dismissButton = { TextButton(onClick = { removeEntry = null }) { Text("Annuler") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Supprimer cette séance ?") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; RepCountStore.deleteWorkout(workoutId); onBack() }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }

    if (pickDate) {
        val initialUtc = w.date.zoned().toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { sel ->
                        val day = Instant.ofEpochMilli(sel).atZone(ZoneOffset.UTC).toLocalDate()
                        val time = w.date.zoned().toLocalTime()
                        val millis = day.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        edit { it.copy(date = millis) }
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annuler") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun EntryCard(
    entry: Entry,
    exerciseName: String,
    category: String?,
    onSets: ((List<SetRec>) -> List<SetRec>) -> Unit,
    onChart: () -> Unit,
    onAutofill: () -> Unit,
    onRemove: () -> Unit,
) {
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    var commentsOpen by remember { mutableStateOf(setOf<Int>()) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exerciseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    category?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                }
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Retirer l'exercice") }
            }
            entry.sets.forEachIndexed { i, set ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(22.dp))
                    OutlinedTextField(
                        value = set.reps,
                        onValueChange = { v -> onSets { sets -> sets.mapIndexed { j, s -> if (j == i) s.copy(reps = v.filter { it.isDigit() }.take(4)) else s } } },
                        label = { Text("Rép.") }, singleLine = true, keyboardOptions = number, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = set.weight,
                        onValueChange = { v -> onSets { sets -> sets.mapIndexed { j, s -> if (j == i) s.copy(weight = v.filter { it.isDigit() || it == ',' || it == '.' }.take(6)) else s } } },
                        label = { Text("Poids") }, suffix = { Text("kg") }, singleLine = true, keyboardOptions = decimal,
                        modifier = Modifier.weight(1.2f),
                    )
                    IconButton(onClick = { commentsOpen = if (i in commentsOpen) commentsOpen - i else commentsOpen + i }) {
                        Icon(
                            Icons.Filled.ChatBubbleOutline, contentDescription = "Commentaire",
                            tint = if (set.comment.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { onSets { sets -> sets.filterIndexed { j, _ -> j != i } }; commentsOpen = emptySet() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Supprimer la série", modifier = Modifier.size(20.dp))
                    }
                }
                if (i in commentsOpen || set.comment.isNotBlank()) {
                    OutlinedTextField(
                        value = set.comment,
                        onValueChange = { v -> onSets { sets -> sets.mapIndexed { j, s -> if (j == i) s.copy(comment = v) else s } } },
                        placeholder = { Text("Commentaire") },
                        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, top = 4.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onChart) { Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "Graphique des poids") }
                IconButton(onClick = onAutofill) { Icon(Icons.Filled.History, contentDescription = "Reprendre poids et répétitions de la dernière fois") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    // La nouvelle série reprend les valeurs de la précédente pour aller plus vite.
                    onSets { sets -> sets + (sets.lastOrNull()?.copy(comment = "") ?: SetRec()) }
                }) { Text("Ajouter une série") }
            }
        }
    }
}
