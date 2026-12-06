package com.ouranos.app.notes

import android.content.Context
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/** Zone de texte Android qui signale les déplacements du curseur. */
private class RichEditText(context: Context) : EditText(context) {
    var onSelection: ((Int, Int) -> Unit)? = null
    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelection?.invoke(selStart, selEnd)
    }
}

private fun EditText.styleAsNote(sizeSp: Float, bold: Boolean, hint: String) {
    background = null
    setTextColor(android.graphics.Color.WHITE)
    setHintTextColor(0xFF6E6E6E.toInt())
    this.hint = hint
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    gravity = Gravity.TOP or Gravity.START
    setPadding(0, 0, 0, 0)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(noteId: Long?, newFolderId: Long?, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by NotesStore.state.collectAsState()
    val initial = remember { noteId?.let { id -> NotesStore.state.value.notes.find { it.id == id } } }

    var currentId by remember { mutableStateOf(initial?.id) }
    var folderId by remember { mutableStateOf(initial?.folderId ?: newFolderId) }
    var favorite by remember { mutableStateOf(initial?.favorite ?: false) }
    var version by remember { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(0 to 0) }

    val titleView = remember {
        EditText(context).apply {
            styleAsNote(22f, true, "Titre")
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_NEXT
            setText(initial?.title.orEmpty())
        }
    }
    val bodyView = remember {
        RichEditText(context).apply {
            styleAsNote(17f, false, "Écris ta note…")
            setText(initial?.text.orEmpty())
            text.applyStyleRanges(initial?.styles.orEmpty())
            isVerticalScrollBarEnabled = true
        }
    }

    fun save() {
        val title = titleView.text.toString()
        val body = bodyView.text
        if (currentId == null && title.isBlank() && body.isBlank()) return
        currentId = NotesStore.saveNote(currentId, title, body.toString(), body.toStyleRanges(), folderId, favorite)
    }

    // Enregistrement automatique après chaque modification.
    DisposableEffect(Unit) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { version++ }
        }
        titleView.addTextChangedListener(watcher)
        bodyView.addTextChangedListener(watcher)
        bodyView.onSelection = { s, e -> selection = s to e }
        onDispose {
            titleView.removeTextChangedListener(watcher)
            bodyView.removeTextChangedListener(watcher)
            bodyView.onSelection = null
            save()
        }
    }
    LaunchedEffect(version, folderId, favorite) {
        if (version == 0 && folderId == initial?.folderId && favorite == (initial?.favorite ?: false)) return@LaunchedEffect
        delay(700)
        save()
    }

    // Action de mise en forme sur la sélection (ou au curseur).
    fun format(action: (Editable, Int, Int) -> Unit) {
        val s = minOf(bodyView.selectionStart, bodyView.selectionEnd).coerceAtLeast(0)
        val e = maxOf(bodyView.selectionStart, bodyView.selectionEnd).coerceAtLeast(0)
        action(bodyView.text, s, e)
        version++
        selection = s to e // rafraîchit l'état des boutons
    }

    val (selStart, selEnd) = selection
    fun active(effect: Effect): Boolean {
        @Suppress("UNUSED_VARIABLE") val v = version
        val t = bodyView.text
        val s = minOf(selStart, selEnd).coerceIn(0, t.length)
        val e = maxOf(selStart, selEnd).coerceIn(0, t.length)
        return t.hasEffect(effect, s, e)
    }

    var confirmDelete by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf(false) }
    var palette by remember { mutableStateOf<Effect?>(null) }
    var sizeMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black),
                title = {},
                navigationIcon = { IconButton(onClick = { save(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
                    IconButton(onClick = { favorite = !favorite }) {
                        if (favorite) Icon(Icons.Filled.Star, contentDescription = "Retirer des favoris", tint = NotesAccent)
                        else Icon(Icons.Filled.StarBorder, contentDescription = "Ajouter aux favoris")
                    }
                    Box {
                        val folder = data.folders.find { it.id == folderId }
                        IconButton(onClick = { folderMenu = true }) {
                            Icon(Icons.Filled.Folder, contentDescription = "Dossier", tint = folder?.let { Color(it.color.toInt()) } ?: Color.White)
                        }
                        if (folderMenu) DropdownMenu(expanded = true, onDismissRequest = { folderMenu = false }) {
                            DropdownMenuItem(text = { Text("Aucun dossier") }, onClick = { folderId = null; folderMenu = false })
                            data.folders.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text(f.name) },
                                    leadingIcon = { Box(Modifier.size(14.dp).background(Color(f.color.toInt()), CircleShape)) },
                                    onClick = { folderId = f.id; folderMenu = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = {
                        save()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, titleView.text.toString())
                            putExtra(Intent.EXTRA_TEXT, listOf(titleView.text.toString(), bodyView.text.toString()).filter { it.isNotBlank() }.joinToString("\n\n"))
                        }
                        context.startActivity(Intent.createChooser(send, "Partager la note"))
                    }) { Icon(Icons.Filled.Share, contentDescription = "Partager") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer") }
                },
            )
        },
        bottomBar = {
            Surface(color = Color(0xFF111111), modifier = Modifier.navigationBarsPadding().imePadding()) {
                Column {
                    HorizontalDivider(color = Color(0xFF2A2A2A))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            Effect.BOLD to Icons.Filled.FormatBold,
                            Effect.ITALIC to Icons.Filled.FormatItalic,
                            Effect.UNDERLINE to Icons.Filled.FormatUnderlined,
                            Effect.STRIKE to Icons.Filled.FormatStrikethrough,
                        ).forEach { (effect, icon) ->
                            IconToggleButton(checked = active(effect), onCheckedChange = { format { t, s, e -> t.toggleEffect(effect, s, e) } }) {
                                Icon(icon, contentDescription = effect.name, tint = if (active(effect)) NotesAccent else Color.White)
                            }
                        }
                        Box {
                            IconButton(onClick = { sizeMenu = true }) { Icon(Icons.Filled.FormatSize, contentDescription = "Taille") }
                            if (sizeMenu) DropdownMenu(expanded = true, onDismissRequest = { sizeMenu = false }) {
                                TextSizes.forEach { (label, size) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        sizeMenu = false
                                        format { t, s, e -> if (size == 1.0) t.removeEffect(Effect.SIZE, s, e) else t.applyEffect(Effect.SIZE, s, e, size) }
                                    })
                                }
                            }
                        }
                        IconButton(onClick = { palette = Effect.COLOR }) { Icon(Icons.Filled.FormatColorText, contentDescription = "Couleur du texte") }
                        IconButton(onClick = { palette = Effect.HIGHLIGHT }) { Icon(Icons.Filled.FormatColorFill, contentDescription = "Surligner") }
                        IconButton(onClick = { format { t, s, e -> t.clearEffects(s, e) } }) { Icon(Icons.Filled.FormatClear, contentDescription = "Effacer la mise en forme") }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
        ) {
            AndroidView(factory = { titleView }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp))
            val folder = data.folders.find { it.id == folderId }
            if (folder != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                    Box(Modifier.size(10.dp).background(Color(folder.color.toInt()), CircleShape))
                    Spacer(Modifier.size(6.dp))
                    Text(folder.name, style = MaterialTheme.typography.labelMedium, color = Color(0xFFB8B8B8))
                }
            }
            // Le texte défile tout seul et garde le curseur visible au-dessus du clavier.
            AndroidView(factory = { bodyView }, modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp))
        }
    }

    palette?.let { effect ->
        val colors = if (effect == Effect.COLOR) TextColors else HighlightColors
        AlertDialog(
            onDismissRequest = { palette = null },
            title = { Text(if (effect == Effect.COLOR) "Couleur du texte" else "Surligner") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    colors.forEach { argb ->
                        Box(
                            Modifier.size(40.dp).background(Color(argb.toInt()), CircleShape)
                                .border(1.dp, Color(0xFF555555), CircleShape)
                                .clickable {
                                    palette = null
                                    format { t, s, e -> t.applyEffect(effect, s, e, argb.toDouble()) }
                                },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { palette = null; format { t, s, e -> t.removeEffect(effect, s, e) } }) {
                    Text(if (effect == Effect.COLOR) "Couleur par défaut" else "Sans surlignage")
                }
            },
            dismissButton = { TextButton(onClick = { palette = null }) { Text("Annuler") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text("Supprimer cette note ?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    currentId?.let { NotesStore.deleteNotes(setOf(it)) }
                    // Vide les champs pour que l'enregistrement automatique ne la recrée pas.
                    currentId = null
                    titleView.setText(""); bodyView.setText("")
                    onBack()
                }) { Text("Supprimer", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}
