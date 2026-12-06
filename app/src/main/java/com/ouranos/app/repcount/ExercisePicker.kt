package com.ouranos.app.repcount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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

/** Choix des exercices (plusieurs à la fois), avec ajout de groupe ou d'exercice par le « + ». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(alreadyIn: Set<Long>, onBack: () -> Unit, onConfirm: (List<Long>) -> Unit) {
    val data by RepCountStore.state.collectAsState()
    var chosen by remember { mutableStateOf(listOf<Long>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var plusMenu by remember { mutableStateOf(false) }
    var newExercise by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exercices") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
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
            Button(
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
                item(key = "c${cat.id}") {
                    Text(
                        cat.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                if (list.isEmpty()) item(key = "e${cat.id}") {
                    Text("Aucun exercice", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp))
                }
                items(list, key = { it.id }) { ex ->
                    val isChosen = ex.id in chosen
                    ListItem(
                        headlineContent = { Text(ex.name) },
                        supportingContent = if (ex.id in alreadyIn) ({ Text("Déjà dans la liste") }) else null,
                        trailingContent = { Checkbox(checked = isChosen, onCheckedChange = null) },
                        modifier = Modifier.clickable { chosen = if (isChosen) chosen - ex.id else chosen + ex.id },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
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
                    if (data.categories.isEmpty()) Text("Crée d'abord un groupe avec le +.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && data.category(catId) != null, onClick = {
                    val id = RepCountStore.addExercise(name, catId)
                    chosen = chosen + id
                    newExercise = false
                }) { Text("Ajouter") }
            },
            dismissButton = { TextButton(onClick = { newExercise = false }) { Text("Annuler") } },
        )
    }
}
