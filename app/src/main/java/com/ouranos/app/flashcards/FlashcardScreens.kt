package com.ouranos.app.flashcards

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card as CardSurface
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.ouranos.app.ui.readLimited
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- Outils communs ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
            }
        },
        actions = { actions() },
    )
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy 'à' HH:mm", Locale.FRENCH)
private fun formatDue(millis: Long): String =
    if (millis <= System.currentTimeMillis()) "à réviser"
    else "le " + dateFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

// ---------- Excel ----------

private fun fileName(name: String) =
    name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().replace(' ', '-').ifBlank { "paquet" }.take(40)

/** Export Excel : renvoie une fonction qui lance l'enregistrement des paquets donnés. */
@Composable
private fun rememberExcelExport(toast: (String) -> Unit): (List<Long>, String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<List<Long>>(emptyList()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Xlsx.MIME)) { uri: Uri? ->
        if (uri != null) {
            val data = FlashcardStore.state.value
            val sheets = data.decks.filter { it.id in pending }.map { d ->
                Sheet(d.name, data.cardsOf(d.id).map { it.front to it.back })
            }
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { Xlsx.write(sheets, it) } }
                .onSuccess { toast("Fichier Excel enregistré") }
                .onFailure { toast("Échec de l'export") }
        }
    }
    return { ids, name -> pending = ids; launcher.launch("${fileName(name)}.xlsx") }
}

/** Import Excel : lit le fichier choisi et passe ses feuilles à [onSheets]. */
@Composable
private fun rememberExcelImport(toast: (String) -> Unit, onSheets: (List<Sheet>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { Xlsx.read(readLimited(context, uri, Xlsx.MAX_FILE).inputStream()) }
                .onSuccess { sheets ->
                    if (sheets.isEmpty()) toast("Aucune carte trouvée : mets le recto en colonne A et le verso en colonne B.")
                    else onSheets(sheets)
                }
                .onFailure { toast(it.message?.takeIf { m -> it is Xlsx.BadFile || m.contains("volumineux") } ?: "Impossible de lire ce fichier.") }
        }
    }
    return {
        launcher.launch(arrayOf(Xlsx.MIME, "application/vnd.ms-excel", "application/octet-stream", "application/zip"))
    }
}

private fun plural(n: Int, word: String) = "$n $word${if (n > 1) "s" else ""}"

// ---------- Liste des paquets ----------

@Composable
fun DecksScreen(onBack: () -> Unit, onOpenDeck: (Long) -> Unit, onOpenSettings: () -> Unit, onOpenNotif: () -> Unit) {
    val data by FlashcardStore.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var choosingExport by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }
    val export = rememberExcelExport(::toast)
    val importExcel = rememberExcelImport(::toast) { sheets ->
        sheets.forEach { FlashcardStore.importDeck(it.name, it.rows) }
        val cards = sheets.sumOf { it.rows.size }
        toast("${plural(sheets.size, "paquet")} importé${if (sheets.size > 1) "s" else ""} (${plural(cards, "carte")})")
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Bar("Flashcards", onBack) {
                IconButton(onClick = onOpenNotif) { Icon(Icons.Filled.Notifications, contentDescription = "Cartes en notification") }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Schedule, contentDescription = "Espacements") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus") }
                    if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Importer depuis Excel") }, onClick = { menu = false; importExcel() })
                        DropdownMenuItem(
                            text = { Text("Exporter en Excel") },
                            enabled = data.decks.isNotEmpty(),
                            onClick = { menu = false; choosingExport = true },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nouveau paquet") },
            )
        },
    ) { padding ->
        if (data.decks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Aucun paquet pour l'instant.\nCrée ton premier paquet avec le bouton en bas.", textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(data.decks, key = { it.id }) { deck ->
                    val total = data.cardsOf(deck.id).size
                    val due = data.dueCards(deck.id).size
                    ListItem(
                        headlineContent = { Text(deck.name) },
                        supportingContent = { Text("$due à réviser · $total carte${if (total > 1) "s" else ""}") },
                        modifier = Modifier.clickable { onOpenDeck(deck.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
    if (adding) {
        NameDialog("Nouveau paquet", "", "Créer", onDismiss = { adding = false }) {
            FlashcardStore.addDeck(it); adding = false
        }
    }
    if (choosingExport) {
        var chosen by remember { mutableStateOf(data.decks.map { it.id }.toSet()) }
        AlertDialog(
            onDismissRequest = { choosingExport = false },
            title = { Text("Exporter en Excel") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Chaque paquet devient une feuille du fichier (colonne A : recto, colonne B : verso).", style = MaterialTheme.typography.bodySmall)
                    data.decks.forEach { deck ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                            chosen = if (deck.id in chosen) chosen - deck.id else chosen + deck.id
                        }) {
                            Checkbox(checked = deck.id in chosen, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(deck.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen.isNotEmpty(), onClick = {
                    choosingExport = false
                    val ids = data.decks.map { it.id }.filter { it in chosen }
                    val name = if (ids.size == 1) data.decks.first { it.id == ids[0] }.name else "flashcards-ouranos"
                    export(ids, name)
                }) { Text("Exporter") }
            },
            dismissButton = { TextButton(onClick = { choosingExport = false }) { Text("Annuler") } },
        )
    }
}

// ---------- Un paquet et ses cartes ----------

@Composable
fun DeckScreen(deckId: Long, onBack: () -> Unit, onReview: (all: Boolean) -> Unit) {
    val data by FlashcardStore.state.collectAsState()
    val deck = data.decks.find { it.id == deckId }
    if (deck == null) return
    val cards = data.cardsOf(deckId).sortedBy { it.dueAt }
    val due = data.dueCards(deckId).size

    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Card?>(null) }
    var adding by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }
    val export = rememberExcelExport(::toast)
    val importExcel = rememberExcelImport(::toast) { sheets ->
        val rows = sheets.flatMap { it.rows }
        FlashcardStore.addCards(deckId, rows)
        toast("${plural(rows.size, "carte")} ajoutée${if (rows.size > 1) "s" else ""}")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Bar(deck.name, onBack) {
                IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = "Renommer") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus") }
                    if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Exporter en Excel") }, onClick = { menu = false; export(listOf(deckId), deck.name) })
                        DropdownMenuItem(text = { Text("Ajouter des cartes depuis Excel") }, onClick = { menu = false; importExcel() })
                        DropdownMenuItem(
                            text = { Text("Supprimer le paquet") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = { menu = false; deleting = true },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nouvelle carte") },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Button(onClick = { onReview(false) }, enabled = due > 0, modifier = Modifier.fillMaxWidth()) {
                        Text(if (due > 0) "Réviser ($due)" else "Rien à réviser pour l'instant")
                    }
                    if (cards.isNotEmpty()) {
                        OutlinedButton(onClick = { onReview(true) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Réviser toutes les cartes (${cards.size})")
                        }
                    }
                }
            }
            items(cards, key = { it.id }) { card ->
                ListItem(
                    headlineContent = { Text(card.front, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(card.back + "\n" + formatDue(card.dueAt), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.clickable { editing = card },
                )
                HorizontalDivider()
            }
        }
    }

    if (renaming) NameDialog("Renommer le paquet", deck.name, "Enregistrer", { renaming = false }) {
        FlashcardStore.renameDeck(deckId, it); renaming = false
    }
    if (deleting) ConfirmDialog("Supprimer « ${deck.name} » et ses ${cards.size} cartes ?", { deleting = false }) {
        deleting = false; onBack(); FlashcardStore.deleteDeck(deckId)
    }
    if (adding) CardDialog(deckId, null, onDismiss = { adding = false })
    editing?.let { CardDialog(deckId, it, onDismiss = { editing = null }) }
}

/** Ajout (card == null) ou modification d'une carte. En ajout, la fenêtre reste ouverte pour enchaîner. */
@Composable
private fun CardDialog(deckId: Long, card: Card?, onDismiss: () -> Unit) {
    var front by remember { mutableStateOf(card?.front ?: "") }
    var back by remember { mutableStateOf(card?.back ?: "") }
    var added by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val suffix = if (added > 0) " ($added ajoutée${if (added > 1) "s" else ""})" else ""
            Text(if (card == null) "Nouvelle carte$suffix" else "Modifier la carte")
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = front, onValueChange = { front = it }, label = { Text("Recto (question)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = back, onValueChange = { back = it }, label = { Text("Verso (réponse)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = front.isNotBlank() && back.isNotBlank(), onClick = {
                if (card == null) {
                    FlashcardStore.addCard(deckId, front, back)
                    front = ""; back = ""; added++
                } else {
                    FlashcardStore.editCard(card.id, front, back); onDismiss()
                }
            }) { Text(if (card == null) "Ajouter" else "Enregistrer") }
        },
        dismissButton = {
            Row {
                if (card != null) TextButton(onClick = { confirmDelete = true }) { Text("Supprimer") }
                TextButton(onClick = onDismiss) { Text(if (card == null) "Fermer" else "Annuler") }
            }
        },
    )
    if (confirmDelete && card != null) ConfirmDialog("Supprimer cette carte ?", { confirmDelete = false }) {
        FlashcardStore.deleteCard(card.id); onDismiss()
    }
}

// ---------- Révision ----------

/** Choix de l'espacement après une réponse : boutons personnalisés + date au choix. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SpacingChoices(intervals: List<Interval>, onChoose: (dueAt: Long) -> Unit) {
    var pickingDate by remember { mutableStateOf(false) }
    Text("Revoir cette carte dans :", style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        intervals.forEach { interval ->
            FilledTonalButton(onClick = { onChoose(System.currentTimeMillis() + interval.minutes * 60_000L) }) {
                Text(interval.label)
            }
        }
        OutlinedButton(onClick = { pickingDate = true }) { Text("Autre date…") }
    }
    if (pickingDate) {
        val tomorrowUtc = LocalDate.now().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = tomorrowUtc)
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    val day = Instant.ofEpochMilli(state.selectedDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    // La carte redevient disponible à 8 h le jour choisi.
                    val dueAt = day.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    pickingDate = false
                    onChoose(dueAt)
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Annuler") } },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun ReviewScreen(deckId: Long, includeAll: Boolean, onBack: () -> Unit) {
    val data by FlashcardStore.state.collectAsState()
    val deckName = data.decks.find { it.id == deckId }?.name ?: ""
    // La liste des cartes de la séance est figée au début.
    val queue = rememberSaveable {
        (if (includeAll) data.cardsOf(deckId).sortedBy { it.dueAt } else data.dueCards(deckId)).map { it.id }.toLongArray()
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var revealed by rememberSaveable { mutableStateOf(false) }

    // Saute les cartes supprimées entre-temps.
    val remaining = queue.drop(index).mapNotNull { id -> data.cards.find { it.id == id } }
    val card = remaining.firstOrNull()

    Scaffold(topBar = { Bar("Révision · $deckName", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (card == null) {
                Spacer(Modifier.height(48.dp))
                Text("Séance terminée 🎉", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("Retour au paquet") }
                return@Column
            }
            Text("${remaining.size} restante${if (remaining.size > 1) "s" else ""}", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(12.dp))
            CardSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(card.front, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    if (revealed) {
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(16.dp))
                        Text(card.back, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            if (!revealed) {
                Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text("Voir la réponse") }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    SpacingChoices(data.intervals) { dueAt ->
                        FlashcardStore.reschedule(card.id, dueAt)
                        index = queue.indexOf(card.id) + 1
                        revealed = false
                    }
                }
            }
        }
    }
}

// ---------- Réglage des espacements ----------

private val units = listOf("min" to 1L, "h" to 60L, "j" to 24L * 60, "sem" to 7L * 24 * 60, "mois" to 30L * 24 * 60)

@Composable
fun IntervalsScreen(onBack: () -> Unit) {
    val data by FlashcardStore.state.collectAsState()
    var amount by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableIntStateOf(2) }
    Scaffold(topBar = { Bar("Boutons d'espacement", onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    "Ces boutons apparaissent après chaque réponse pour choisir quand revoir la carte. " +
                        "Le bouton « Autre date… » est toujours disponible en plus.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(data.intervals, key = { it.minutes }) { interval ->
                ListItem(
                    headlineContent = { Text(interval.label) },
                    trailingContent = {
                        IconButton(
                            enabled = data.intervals.size > 1,
                            onClick = { FlashcardStore.setIntervals(data.intervals - interval) },
                        ) { Icon(Icons.Filled.Close, contentDescription = "Retirer") }
                    },
                )
                HorizontalDivider()
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Ajouter un bouton", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { v -> amount = v.filter { it.isDigit() }.take(4) },
                            label = { Text("Durée") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(110.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Button(
                            enabled = (amount.toLongOrNull() ?: 0L) > 0,
                            onClick = {
                                FlashcardStore.setIntervals(data.intervals + Interval(amount.toLong() * units[unit].second))
                                amount = ""
                            },
                        ) { Text("Ajouter") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        units.forEachIndexed { i, (label, _) ->
                            FilterChip(selected = unit == i, onClick = { unit = i }, label = { Text(label) })
                        }
                    }
                }
            }
        }
    }
}
