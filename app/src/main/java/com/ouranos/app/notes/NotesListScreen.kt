package com.ouranos.app.notes

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CardColor = Color(0xFF161616)
private val Muted = Color(0xFF9A9A9A)
private val frenchOrder = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }
private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
private val yearFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)

private fun formatDate(millis: Long): String {
    val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    return when {
        dt.toLocalDate() == today -> timeFormat.format(dt)
        dt.year == today.year -> dayFormat.format(dt)
        else -> yearFormat.format(dt)
    }
}

/** Filtre en haut de la liste : toutes, favoris ou un dossier. */
private const val ALL = -1L
private const val FAVORITES = -2L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesListScreen(onMenu: () -> Unit, onOpen: (Long) -> Unit, onNew: (folderId: Long?) -> Unit) {
    val context = LocalContext.current
    val data by NotesStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var filter by rememberSaveable { mutableStateOf(ALL) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var selecting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sortDialog by remember { mutableStateOf(false) }
    var folderEdit by remember { mutableStateOf<Folder?>(null) } // id 0 = nouveau dossier
    var manageFolders by remember { mutableStateOf(false) }
    var moveDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var exportIds by remember { mutableStateOf<Set<Long>?>(null) }

    if (filter >= 0 && data.folders.none { it.id == filter }) filter = ALL

    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }
    fun endSelection() { selecting = false; selected = emptySet() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(NotesStore.exportJson(exportIds).toByteArray()) }
            }.onSuccess { toast("Notes exportées") }.onFailure { toast("Échec de l'export") }
            endSelection()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        var notes = 0
        uris.forEach { uri ->
            runCatching {
                // Refuse les fichiers trop gros (plus de 5 Mo) pour éviter de bloquer l'appli.
                val bytes = context.contentResolver.openInputStream(uri)!!.use { input ->
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        buf.write(chunk, 0, n)
                        require(buf.size() <= 5 * 1024 * 1024) { "Fichier trop volumineux" }
                    }
                    buf.toByteArray()
                }
                val text = String(bytes, Charsets.UTF_8)
                val imported = NotesStore.importJson(text)
                if (imported != null) notes += imported
                else {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                    NotesStore.importPlainText(name, text, filter.takeIf { it >= 0 })
                    notes++
                }
            }
        }
        if (uris.isNotEmpty()) toast(if (notes > 0) "$notes note${if (notes > 1) "s" else ""} importée${if (notes > 1) "s" else ""}" else "Aucune note importée")
    }
    fun export(ids: Set<Long>?) {
        exportIds = ids
        exportLauncher.launch("notes-ouranos-${LocalDate.now()}.json")
    }

    BackHandler(enabled = selecting || searching) {
        if (selecting) endSelection() else { searching = false; query = "" }
    }

    val q = query.trim()
    val shown = data.notes
        .filter {
            when (filter) {
                ALL -> true
                FAVORITES -> it.favorite
                else -> it.folderId == filter
            }
        }
        .filter { q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.text.contains(q, ignoreCase = true) }
        .let { list ->
            when (data.sort) {
                NoteSort.MODIFIED -> list.sortedByDescending { it.updatedAt }
                NoteSort.CREATED -> list.sortedByDescending { it.createdAt }
                NoteSort.TITLE -> list.sortedWith(compareBy(frenchOrder) { it.title.ifBlank { it.text } })
            }
        }
    val folderTitle = when (filter) {
        ALL -> "Notes"
        FAVORITES -> "Favoris"
        else -> data.folders.find { it.id == filter }?.name ?: "Notes"
    }

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val barColors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            when {
                selecting -> TopAppBar(
                    colors = barColors,
                    navigationIcon = { IconButton(onClick = { endSelection() }) { Icon(Icons.Filled.Close, contentDescription = "Annuler la sélection") } },
                    title = { Text("${selected.size} sélectionnée${if (selected.size > 1) "s" else ""}") },
                    actions = {
                        IconButton(onClick = { selected = if (selected.size == shown.size) emptySet() else shown.map { it.id }.toSet() }) {
                            Icon(Icons.Filled.SelectAll, contentDescription = "Tout sélectionner")
                        }
                        val allFav = selected.isNotEmpty() && data.notes.filter { it.id in selected }.all { it.favorite }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { NotesStore.setFavorite(selected, !allFav); endSelection() }) {
                            Icon(if (allFav) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = "Favoris")
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { moveDialog = true }) {
                            Icon(Icons.Filled.DriveFileMove, contentDescription = "Déplacer")
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { export(selected) }) {
                            Icon(Icons.Filled.FileUpload, contentDescription = "Exporter")
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Supprimer")
                        }
                    },
                )
                searching -> TopAppBar(
                    colors = barColors,
                    navigationIcon = {
                        IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Fermer la recherche") }
                    },
                    title = {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Rechercher une note") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )
                else -> TopAppBar(
                    colors = barColors,
                    navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Menu") } },
                    title = { Text(folderTitle, fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, contentDescription = "Rechercher") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus d'options") }
                            if (menu) DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Sélectionner") }, onClick = { menu = false; selecting = true })
                                DropdownMenuItem(
                                    text = { Text(if (data.grid) "Afficher en liste" else "Afficher en grille") },
                                    onClick = { menu = false; NotesStore.setGrid(!data.grid) },
                                )
                                DropdownMenuItem(text = { Text("Trier") }, onClick = { menu = false; sortDialog = true })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Créer un dossier") }, onClick = {
                                    menu = false; folderEdit = Folder(0, "", FolderColors[data.folders.size % FolderColors.size])
                                })
                                DropdownMenuItem(text = { Text("Gérer les dossiers") }, onClick = { menu = false; manageFolders = true })
                                DropdownMenuItem(text = { Text("Favoris") }, onClick = { menu = false; filter = FAVORITES })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Exporter toutes les notes") }, onClick = { menu = false; export(null) })
                                DropdownMenuItem(text = { Text("Importer") }, onClick = {
                                    menu = false; importLauncher.launch(arrayOf("application/json", "text/plain", "text/*"))
                                })
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selecting) {
                FloatingActionButton(
                    onClick = { onNew(filter.takeIf { it >= 0 }) },
                    containerColor = NotesAccent,
                    contentColor = Color(0xFF2A1E00),
                    shape = CircleShape,
                ) { Icon(Icons.Filled.Add, contentDescription = "Nouvelle note") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Filtres : toutes, favoris, dossiers
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val chipColors = FilterChipDefaults.filterChipColors(
                    containerColor = Color(0xFF141414),
                    selectedContainerColor = Color(0xFF2C2C2C),
                    labelColor = Color(0xFFCFCFCF),
                    selectedLabelColor = Color.White,
                )
                FilterChip(selected = filter == ALL, onClick = { filter = ALL }, label = { Text("Toutes (${data.notes.size})") }, colors = chipColors)
                FilterChip(
                    selected = filter == FAVORITES, onClick = { filter = FAVORITES },
                    label = { Text("Favoris") },
                    leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, tint = NotesAccent, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                )
                data.folders.sortedWith(compareBy(frenchOrder) { it.name }).forEach { f ->
                    FilterChip(
                        selected = filter == f.id, onClick = { filter = f.id },
                        label = { Text(f.name) },
                        leadingIcon = { Box(Modifier.size(12.dp).background(Color(f.color.toInt()), CircleShape)) },
                        colors = chipColors,
                        border = BorderStroke(1.dp, Color(f.color.toInt()).copy(alpha = 0.6f)),
                    )
                }
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (q.isNotEmpty()) "Aucune note ne contient « $q »" else "Aucune note ici.\nAppuie sur + pour en créer une.",
                        color = Muted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                return@Column
            }
            val onClick: (Note) -> Unit = { n ->
                if (selecting) selected = if (n.id in selected) selected - n.id else selected + n.id
                else onOpen(n.id)
            }
            val onLong: (Note) -> Unit = { n -> selecting = true; selected = selected + n.id }
            if (data.grid) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(shown, key = { it.id }) { n ->
                        NoteCard(n, data.folders.find { it.id == n.folderId }, true, selecting, n.id in selected, { onClick(n) }, { onLong(n) })
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(shown, key = { it.id }) { n ->
                        NoteCard(n, data.folders.find { it.id == n.folderId }, false, selecting, n.id in selected, { onClick(n) }, { onLong(n) })
                    }
                }
            }
        }
    }

    if (sortDialog) {
        AlertDialog(
            onDismissRequest = { sortDialog = false },
            title = { Text("Trier par") },
            text = {
                Column {
                    NoteSort.entries.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { NotesStore.setSort(s); sortDialog = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = data.sort == s, onClick = { NotesStore.setSort(s); sortDialog = false })
                            Text(s.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sortDialog = false }) { Text("Fermer") } },
        )
    }

    folderEdit?.let { f ->
        FolderDialog(
            initial = f,
            onDismiss = { folderEdit = null },
            onSave = { name, color ->
                if (f.id == 0L) NotesStore.addFolder(name, color) else NotesStore.editFolder(f.id, name, color)
                folderEdit = null
            },
        )
    }

    if (manageFolders) {
        var deleting by remember { mutableStateOf<Folder?>(null) }
        AlertDialog(
            onDismissRequest = { manageFolders = false },
            title = { Text("Dossiers") },
            text = {
                Column {
                    if (data.folders.isEmpty()) Text("Aucun dossier pour l'instant.", color = Muted)
                    data.folders.sortedWith(compareBy(frenchOrder) { it.name }).forEach { f ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Box(Modifier.size(18.dp).background(Color(f.color.toInt()), CircleShape)) },
                            headlineContent = { Text(f.name) },
                            supportingContent = { Text("${data.notes.count { it.folderId == f.id }} note(s)") },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { folderEdit = f }) { Icon(Icons.Filled.Edit, contentDescription = "Modifier") }
                                    IconButton(onClick = { deleting = f }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer") }
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { folderEdit = Folder(0, "", FolderColors[data.folders.size % FolderColors.size]) }) { Text("Nouveau dossier") }
            },
            dismissButton = { TextButton(onClick = { manageFolders = false }) { Text("Fermer") } },
        )
        deleting?.let { f ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                text = { Text("Supprimer le dossier « ${f.name} » ? Ses notes sont conservées, sans dossier.") },
                confirmButton = { TextButton(onClick = { NotesStore.deleteFolder(f.id); deleting = null }) { Text("Supprimer") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Annuler") } },
            )
        }
    }

    if (moveDialog) {
        AlertDialog(
            onDismissRequest = { moveDialog = false },
            title = { Text("Déplacer vers") },
            text = {
                Column {
                    Text(
                        "Aucun dossier",
                        Modifier.fillMaxWidth().clickable { NotesStore.moveNotes(selected, null); moveDialog = false; endSelection() }.padding(vertical = 12.dp),
                    )
                    data.folders.sortedWith(compareBy(frenchOrder) { it.name }).forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable { NotesStore.moveNotes(selected, f.id); moveDialog = false; endSelection() }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).background(Color(f.color.toInt()), CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text(f.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveDialog = false }) { Text("Annuler") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Supprimer ${selected.size} note${if (selected.size > 1) "s" else ""} ?") },
            confirmButton = {
                TextButton(onClick = { NotesStore.deleteNotes(selected); confirmDelete = false; endSelection() }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note, folder: Folder?, grid: Boolean, selecting: Boolean, isSelected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit,
) {
    Surface(
        color = CardColor,
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(2.dp, NotesAccent) else null,
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    note.title.ifBlank { "Sans titre" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (note.title.isBlank()) Muted else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selecting) {
                    Icon(
                        if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) NotesAccent else Muted,
                        modifier = Modifier.size(20.dp),
                    )
                } else if (note.favorite) {
                    Icon(Icons.Filled.Star, contentDescription = "Favori", tint = NotesAccent, modifier = Modifier.size(18.dp))
                }
            }
            if (note.text.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    previewOf(note.text, note.styles),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD6D6D6),
                    maxLines = if (grid) 8 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (folder != null) {
                    Box(Modifier.size(8.dp).background(Color(folder.color.toInt()), CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(folder.name, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                }
                Text(formatDate(note.updatedAt), style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderDialog(initial: Folder, onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Nouveau dossier" else "Modifier le dossier") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom") }, singleLine = true)
                Spacer(Modifier.height(16.dp))
                Text("Couleur", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FolderColors.forEach { c ->
                        Box(
                            Modifier.size(36.dp).background(Color(c.toInt()), CircleShape)
                                .border(3.dp, if (c == color) Color.White else Color.Transparent, CircleShape)
                                .clickable { color = c },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, color) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
