package com.ouranos.app.repcount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.Collator
import java.util.Locale

private val order = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }

/**
 * Liste des exercices par groupe (groupes repliés par défaut).
 * Mode choix : on coche des exercices à ajouter. Mode gestion ([manage]) : on sélectionne
 * exercices ou groupes pour les supprimer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(
    alreadyIn: Set<Long>,
    onBack: () -> Unit,
    onConfirm: (List<Long>) -> Unit,
    manage: Boolean = false,
) {
    val data by RepCountStore.state.collectAsState()
    var chosen by remember { mutableStateOf(listOf<Long>()) }
    var chosenGroups by remember { mutableStateOf(setOf<Long>()) }
    var openGroups by remember { mutableStateOf(listOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var plusMenu by remember { mutableStateOf(false) }
    var newExercise by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    var editingEx by remember { mutableStateOf<Exercise?>(null) }
    var editingCat by remember { mutableStateOf<Category?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (manage) "Groupes et exercices" else "Exercices") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
                    if (manage && (chosen.isNotEmpty() || chosenGroups.isNotEmpty())) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer la sélection") }
                    }
                    Box {
                        IconButton(onClick = { plusMenu = true }) { Icon(Icons.Filled.Add, contentDescription = "Ajouter") }
                        if (plusMenu) DropdownMenu(expanded = true, onDismissRequest = { plusMenu = false }) {
                            DropdownMenuItem(text = { Text("Ajouter un exercice") }, onClick = { plusMenu = false; newExercise = true })
                            DropdownMenuItem(text = { Text("Ajouter un groupe") }, onClick = { plusMenu = false; newGroup = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!manage) Button(
                onClick = { onConfirm(chosen) },
                enabled = chosen.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            ) { Text(if (chosen.isEmpty()) "Sélectionne des exercices" else "Ajouter (${chosen.size})") }
        },
    ) { padding ->
        val q = query.trim()
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Rechercher un exercice") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true, shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            data.categories.sortedWith(compareBy(order) { it.name }).forEach { cat ->
                val list = data.exercises.filter { it.categoryId == cat.id && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
                    .sortedWith(compareBy(order) { it.name })
                if (list.isEmpty() && q.isNotEmpty()) return@forEach
                // En recherche, les groupes qui correspondent s'ouvrent tout seuls.
                val open = q.isNotEmpty() || cat.id in openGroups
                val total = data.exercises.count { it.categoryId == cat.id }
                item(key = "c${cat.id}") {
                    ListItem(
                        headlineContent = { Text(cat.name, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                        supportingContent = { Text("$total exercice${if (total > 1) "s" else ""}") },
                        leadingContent = if (manage) ({
                            Checkbox(
                                checked = cat.id in chosenGroups,
                                onCheckedChange = { chosenGroups = if (it) chosenGroups + cat.id else chosenGroups - cat.id },
                            )
                        }) else null,
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (manage) IconButton(onClick = { editingCat = cat }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Renommer le groupe")
                                }
                                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable { openGroups = if (cat.id in openGroups) openGroups - cat.id else openGroups + cat.id },
                    )
                    HorizontalDivider()
                }
                if (!open) return@forEach
                if (list.isEmpty()) item(key = "e${cat.id}") {
                    Text("Aucun exercice", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp))
                }
                items(list, key = { it.id }) { ex ->
                    val isChosen = ex.id in chosen
                    ListItem(
                        headlineContent = { Text(ex.name) },
                        supportingContent = if (ex.id in alreadyIn) ({ Text("Déjà dans la liste") }) else null,
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (manage) IconButton(onClick = { editingEx = ex }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Renommer l'exercice")
                                }
                                Checkbox(checked = isChosen || cat.id in chosenGroups, onCheckedChange = null)
                            }
                        },
                        modifier = Modifier.padding(start = 16.dp).clickable { chosen = if (isChosen) chosen - ex.id else chosen + ex.id },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (confirmDelete) {
        val groupNames = data.categories.filter { it.id in chosenGroups }.map { it.name }
        val looseEx = chosen.filter { id -> data.exercise(id)?.categoryId?.let { it in chosenGroups } != true }
        val exCount = looseEx.size + data.exercises.count { it.categoryId in chosenGroups }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Attention") },
            text = {
                Text(
                    buildString {
                        if (groupNames.isNotEmpty()) append("Groupe${if (groupNames.size > 1) "s" else ""} supprimé${if (groupNames.size > 1) "s" else ""} : ${groupNames.joinToString(", ")}.\n")
                        append("$exCount exercice${if (exCount > 1) "s" else ""} ser${if (exCount > 1) "ont" else "a"} supprimé${if (exCount > 1) "s" else ""}, ")
                        append("ainsi que ${if (exCount > 1) "leurs" else "ses"} statistiques et séries enregistrées. Cette action est définitive.")
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (looseEx.isNotEmpty()) RepCountStore.deleteExercises(looseEx.toSet())
                    if (chosenGroups.isNotEmpty()) RepCountStore.deleteCategories(chosenGroups)
                    chosen = emptyList(); chosenGroups = emptySet(); confirmDelete = false
                }) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }

    editingCat?.let { cat ->
        var name by rememberSaveable(cat.id) { mutableStateOf(cat.name) }
        AlertDialog(
            onDismissRequest = { editingCat = null },
            title = { Text("Renommer le groupe") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom du groupe") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { RepCountStore.renameCategory(cat.id, name); editingCat = null }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { editingCat = null }) { Text("Annuler") } },
        )
    }

    editingEx?.let { ex ->
        var name by rememberSaveable(ex.id) { mutableStateOf(ex.name) }
        var catId by rememberSaveable(ex.id) { mutableStateOf(ex.categoryId) }
        var cardio by rememberSaveable(ex.id) { mutableStateOf(ex.cardio) }
        var expanded by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editingEx = null },
            title = { Text("Modifier l'exercice") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true)
                    Spacer(Modifier.height(12.dp))
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                        OutlinedTextField(
                            value = data.category(catId)?.name ?: "Choisir un groupe",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Groupe") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            data.categories.sortedWith(compareBy(order) { it.name }).forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { catId = c.id; expanded = false })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilterChip(selected = !cardio, onClick = { cardio = false }, label = { Text("Musculation") })
                        androidx.compose.material3.FilterChip(selected = cardio, onClick = { cardio = true }, label = { Text("Course (temps, distance)") })
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Le nouveau nom s'applique partout : séances passées, routines et statistiques sont conservées.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && data.category(catId) != null, onClick = {
                    RepCountStore.editExercise(ex.id, name, catId, cardio)
                    if (catId !in openGroups) openGroups = openGroups + catId
                    editingEx = null
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { editingEx = null }) { Text("Annuler") } },
        )
    }

    if (newGroup) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newGroup = false },
            title = { Text("Nouveau groupe") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom du groupe") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { RepCountStore.addCategory(name); newGroup = false }) { Text("Créer") } },
            dismissButton = { TextButton(onClick = { newGroup = false }) { Text("Annuler") } },
        )
    }

    if (newExercise) {
        var name by rememberSaveable { mutableStateOf("") }
        var catId by rememberSaveable { mutableStateOf(data.categories.firstOrNull()?.id ?: -1L) }
        var cardio by rememberSaveable { mutableStateOf(false) }
        var expanded by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { newExercise = false },
            title = { Text("Nouvel exercice") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true)
                    Spacer(Modifier.height(12.dp))
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                        OutlinedTextField(
                            value = data.category(catId)?.name ?: "Choisir un groupe",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Groupe") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            data.categories.sortedWith(compareBy(order) { it.name }).forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { catId = c.id; expanded = false })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilterChip(selected = !cardio, onClick = { cardio = false }, label = { Text("Musculation") })
                        androidx.compose.material3.FilterChip(selected = cardio, onClick = { cardio = true }, label = { Text("Course (temps, distance)") })
                    }
                    if (data.categories.isEmpty()) Text("Crée d'abord un groupe avec le +.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && data.category(catId) != null, onClick = {
                    val id = RepCountStore.addExercise(name, catId, cardio)
                    if (!manage) chosen = chosen + id
                    if (catId !in openGroups) openGroups = openGroups + catId
                    newExercise = false
                }) { Text("Ajouter") }
            },
            dismissButton = { TextButton(onClick = { newExercise = false }) { Text("Annuler") } },
        )
    }
}
