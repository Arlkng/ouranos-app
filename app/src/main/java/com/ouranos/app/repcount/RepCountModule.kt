package com.ouranos.app.repcount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("MMM", Locale.FRENCH)
private val weekdayFormat = DateTimeFormatter.ofPattern("EEE", Locale.FRENCH)

@Composable
fun RepCountModule(onExit: () -> Unit) {
    val context = LocalContext.current
    remember { RepCountStore.init(context); true }
    val nav = rememberNavController()
    RepCountTheme {
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            RepCountHome(
                onExit = onExit,
                onOpenWorkout = { nav.navigate("workout/$it") },
                onNewWorkout = { nav.navigate("workout/${RepCountStore.newWorkout()}") },
                onOpenRoutine = { nav.navigate("routine/$it") },
                onNewRoutine = { nav.navigate("routine/${RepCountStore.saveRoutine(null, "", emptyList())}") },
                onManageExercises = { nav.navigate("manage") },
                onOpenWeight = { nav.navigate("stats/weight") },
                onOpenMeasures = { nav.navigate("stats/measures") },
                onOpenRecords = { nav.navigate("stats/records") },
                onOpenExercise = { nav.navigate("stats/exercise/${it ?: -1L}") },
            )
        }
        composable("stats/weight") { WeightScreen(onBack = { nav.popBackStack() }) }
        composable("stats/exercise/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            ExerciseStatsScreen(e.arguments!!.getLong("id").takeIf { it >= 0 }, onBack = { nav.popBackStack() })
        }
        composable("stats/records") { RecordsScreen(onBack = { nav.popBackStack() }) }
        composable("stats/measures") {
            MeasuresScreen(
                onBack = { nav.popBackStack() },
                onChoose = { nav.navigate("stats/measures/choose") },
                onOpen = { nav.navigate("stats/measure/$it") },
            )
        }
        composable("stats/measures/choose") { MeasureChooserScreen(onBack = { nav.popBackStack() }) }
        composable("stats/measure/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            MeasureScreen(e.arguments!!.getLong("id"), onBack = { nav.popBackStack() })
        }
        composable("manage") {
            ExercisePickerScreen(alreadyIn = emptySet(), onBack = { nav.popBackStack() }, onConfirm = {}, manage = true)
        }
        composable("workout/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            WorkoutScreen(id, onBack = { nav.popBackStack() }, onAddExercises = { nav.navigate("pick/workout/$id") })
        }
        composable("routine/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            RoutineScreen(id, onBack = { nav.popBackStack() }, onAddExercises = { nav.navigate("pick/routine/$id") })
        }
        composable(
            "pick/{kind}/{id}",
            arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.LongType }),
        ) { e ->
            val kind = e.arguments!!.getString("kind")
            val id = e.arguments!!.getLong("id")
            val data = RepCountStore.state.value
            val already = if (kind == "workout") data.workouts.find { it.id == id }?.entries?.map { it.exerciseId }.orEmpty().toSet()
            else data.routines.find { it.id == id }?.exerciseIds.orEmpty().toSet()
            ExercisePickerScreen(
                alreadyIn = already,
                onBack = { nav.popBackStack() },
                onConfirm = { ids ->
                    if (kind == "workout") RepCountStore.addExercisesToWorkout(id, ids) else RepCountStore.addExercisesToRoutine(id, ids)
                    nav.popBackStack()
                },
            )
        }
    }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    JOURNAL("Journal de bord", Icons.AutoMirrored.Filled.MenuBook),
    ROUTINES("Routines", Icons.Filled.Repeat),
    STATS("Statistiques", Icons.Filled.BarChart),
    NUTRITION("Nutrition", Icons.Filled.Restaurant),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepCountHome(
    onExit: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onNewWorkout: () -> Unit,
    onOpenRoutine: (Long) -> Unit,
    onNewRoutine: () -> Unit,
    onManageExercises: () -> Unit,
    onOpenWeight: () -> Unit,
    onOpenMeasures: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenExercise: (Long?) -> Unit,
) {
    // Les onglets se suivent dans un pager : glisser à gauche ou à droite pour changer de page.
    val pager = androidx.compose.foundation.pager.rememberPagerState { Tab.entries.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tab = pager.currentPage
    val current = Tab.entries[tab]
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (current == Tab.JOURNAL) "RepCount" else current.label) },
                navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
                    if (current == Tab.ROUTINES) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus d'options") }
                            if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Afficher groupes / exercices") }, onClick = { menu = false; onManageExercises() })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    )
                }
            }
        },
        floatingActionButton = {
            when (current) {
                Tab.JOURNAL -> FloatingActionButton(onClick = onNewWorkout) { Icon(Icons.Filled.Add, contentDescription = "Ajouter un entraînement") }
                Tab.ROUTINES -> FloatingActionButton(onClick = onNewRoutine) { Icon(Icons.Filled.Add, contentDescription = "Nouvelle routine") }
                Tab.STATS, Tab.NUTRITION -> Unit
            }
        },
    ) { padding ->
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().padding(padding),
            beyondViewportPageCount = 1,
        ) { page ->
            Box(Modifier.fillMaxSize()) {
            when (Tab.entries[page]) {
                Tab.JOURNAL -> JournalTab(onOpenWorkout)
                Tab.ROUTINES -> RoutinesTab(onOpenRoutine)
                Tab.STATS -> StatsTab(onOpenWeight, onOpenMeasures, onOpenRecords, onOpenExercise)
                Tab.NUTRITION -> NutritionTab()
            }
            }
        }
    }
}

// ---------- Journal de bord ----------

@Composable
private fun JournalTab(onOpen: (Long) -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val workouts = data.workouts.sortedByDescending { it.date }
    if (workouts.isEmpty()) {
        Empty("Aucun entraînement pour l'instant.\nAppuie sur + pour commencer ta séance.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(workouts, key = { it.id }) { w ->
            val d = w.date.zoned()
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.width(56.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(weekdayFormat.format(d).trimEnd('.'), style = MaterialTheme.typography.labelMedium)
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        monthFormat.format(d).trimEnd('.') + if (d.year != LocalDate.now().year) " ${d.year % 100}" else "",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Card(Modifier.weight(1f).clickable { onOpen(w.id) }) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                w.name.ifBlank { "Séance" }, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                            )
                            if (!w.finished) Text("En cours", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (w.entries.isEmpty()) {
                            Text("Aucun exercice", style = MaterialTheme.typography.bodySmall)
                        }
                        w.entries.forEach { e ->
                            val name = data.exercise(e.exerciseId)?.name ?: "Exercice supprimé"
                            val n = e.sets.size
                            val best = e.sets.mapNotNull { it.weightValue }.maxOrNull()
                            val dist = e.sets.mapNotNull { it.distanceValue }.sum()
                            val secs = e.sets.mapNotNull { it.durationSeconds }.sum()
                            Text(
                                if (data.exercise(e.exerciseId)?.cardio == true)
                                    "• $name" + listOfNotNull(
                                        km(dist).takeIf { dist > 0 }, duration(secs).takeIf { secs > 0 },
                                        pace(secs / dist).takeIf { dist > 0 && secs > 0 },
                                    ).joinToString(" · ", prefix = " — ").takeIf { dist > 0 || secs > 0 }.orEmpty()
                                else "• $name — $n série${if (n > 1) "s" else ""}" + (best?.let { " · ${kg(it)}" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------- Routines ----------

@Composable
private fun RoutinesTab(onOpen: (Long) -> Unit) {
    val data by RepCountStore.state.collectAsState()
    if (data.routines.isEmpty()) {
        Empty("Une routine est une liste d'exercices toute prête.\nAppuie sur + pour en créer une.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(data.routines, key = { it.id }) { r ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(r.id) }) {
                Column(Modifier.padding(14.dp)) {
                    Text(r.name.ifBlank { "Routine sans nom" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        r.exerciseIds.mapNotNull { data.exercise(it)?.name }.joinToString(" · ").ifBlank { "Aucun exercice" },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineScreen(routineId: Long, onBack: () -> Unit, onAddExercises: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val r = data.routines.find { it.id == routineId } ?: return
    var confirmDelete by remember { mutableStateOf(false) }
    fun leave() {
        val cur = RepCountStore.state.value.routines.find { it.id == routineId }
        if (cur != null && cur.name.isBlank() && cur.exerciseIds.isEmpty()) RepCountStore.deleteRoutine(routineId)
        onBack()
    }
    androidx.activity.compose.BackHandler { leave() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Routine") },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer la routine") } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(
                    value = r.name, onValueChange = { RepCountStore.saveRoutine(routineId, it, r.exerciseIds) },
                    label = { Text("Nom de la routine") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            items(r.exerciseIds, key = { it }) { exId ->
                val ex = data.exercise(exId)
                ListItem(
                    headlineContent = { Text(ex?.name ?: "Exercice supprimé") },
                    supportingContent = { ex?.let { e -> data.category(e.categoryId)?.let { Text(it.name) } } },
                    trailingContent = {
                        IconButton(onClick = { RepCountStore.saveRoutine(routineId, r.name, r.exerciseIds - exId) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Retirer")
                        }
                    },
                )
            }
            item {
                OutlinedButton(onClick = onAddExercises, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ajouter un exercice")
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Supprimer cette routine ?") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; RepCountStore.deleteRoutine(routineId); onBack() }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
internal fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun Empty(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center)
    }
}
