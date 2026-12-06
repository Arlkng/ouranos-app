package com.ouranos.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.ouranos.app.AppModule
import com.ouranos.app.allModules
import com.ouranos.app.ui.theme.Glow
import com.ouranos.app.ui.theme.NightBlue
import com.ouranos.app.ui.theme.SkyBackground

/** Fond des tuiles de la page Modules. */
val TileGray = Color(0xFFA3A3A3)
private val TileContent = Color(0xFF15183F)

private fun moduleById(id: String): AppModule? = allModules.find { it.id == id }
private fun ModulesLayout.nameOf(m: AppModule) = names[m.id] ?: m.title

/** Ce qu'on est en train de renommer. */
private sealed interface RenameTarget {
    data class Module(val module: AppModule, val current: String) : RenameTarget
    data class Group(val id: Long, val current: String) : RenameTarget
}

@Composable
fun ModulesScreen(onMenu: () -> Unit, onOpen: (AppModule) -> Unit) {
    val layout by ModulesLayoutStore.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var openGroupId by rememberSaveable { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<RenameTarget?>(null) }

    // État du glisser-déposer
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var menuKey by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val hoverKey: String? = dragKey?.let { k ->
        bounds[k]?.let { r ->
            val center = r.center + dragOffset
            layout.items.map { it.key }.firstOrNull { it != k && bounds[it]?.contains(center) == true }
        }
    }

    SkyBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { SkyTopBar(onMenu, "Modules") },
            bottomBar = {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher un module") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    ),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
                )
            },
        ) { padding ->
            val q = query.trim()
            if (q.isNotEmpty()) {
                // Recherche : tous les modules, y compris ceux rangés dans des groupes.
                val results = layout.items
                    .flatMap { if (it is GroupItem) it.moduleIds else listOf((it as ModuleItem).moduleId) }
                    .mapNotNull { moduleById(it) }
                    .filter { layout.nameOf(it).contains(q, ignoreCase = true) }
                if (results.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Aucun module ne correspond à « $q »", textAlign = TextAlign.Center)
                    }
                } else {
                    ModuleGrid(Modifier.padding(padding)) {
                        items(results, key = { it.id }) { m ->
                            SimpleModuleTile(
                                module = m,
                                name = layout.nameOf(m),
                                onClick = { onOpen(m) },
                                menu = { close ->
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        close(); renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                },
                            )
                        }
                    }
                }
                return@Scaffold
            }

            ModuleGrid(Modifier.padding(padding)) {
                items(layout.items, key = { it.key }) { item ->
                    val dragging = dragKey == item.key
                    Box(
                        Modifier
                            .zIndex(if (dragging) 1f else 0f)
                            .onGloballyPositioned { bounds[item.key] = it.boundsInRoot() }
                            .pointerInput(item.key) {
                                var moved = 0f
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        moved = 0f
                                        dragKey = item.key
                                        dragOffset = Offset.Zero
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        moved += amount.getDistance()
                                        dragOffset += amount
                                    },
                                    onDragEnd = {
                                        val target = hoverKeyFor(item.key, dragOffset, bounds, layout)
                                        if (moved < 24f) {
                                            menuKey = item.key // appui long sans déplacement : menu
                                        } else if (target != null) {
                                            ModulesLayoutStore.dropOn(item.key, target)
                                        }
                                        dragKey = null
                                        dragOffset = Offset.Zero
                                    },
                                    onDragCancel = { dragKey = null; dragOffset = Offset.Zero },
                                )
                            }
                            .graphicsLayer {
                                if (dragging) {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                    scaleX = 1.08f
                                    scaleY = 1.08f
                                    alpha = 0.9f
                                }
                            },
                    ) {
                        val highlighted = hoverKey == item.key
                        when (item) {
                            is ModuleItem -> {
                                val m = moduleById(item.moduleId) ?: return@Box
                                TileCard(highlighted, onClick = { onOpen(m) }) {
                                    TileLabel(layout.nameOf(m)) {
                                        Icon(m.icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = TileContent)
                                    }
                                }
                                DropdownMenu(expanded = menuKey == item.key, onDismissRequest = { menuKey = null }) {
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        menuKey = null; renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                }
                            }
                            is GroupItem -> {
                                TileCard(highlighted, onClick = { openGroupId = item.id }) {
                                    TileLabel(item.name) { GroupIcons(item.moduleIds) }
                                }
                                DropdownMenu(expanded = menuKey == item.key, onDismissRequest = { menuKey = null }) {
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        menuKey = null; renaming = RenameTarget.Group(item.id, item.name)
                                    })
                                    DropdownMenuItem(text = { Text("Défaire le groupe") }, onClick = {
                                        menuKey = null; ModulesLayoutStore.ungroup(item.id)
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Contenu d'un groupe ouvert
    val group = layout.items.firstOrNull { it is GroupItem && it.id == openGroupId } as GroupItem?
    if (openGroupId != null && group == null) openGroupId = null
    group?.let { g ->
        Dialog(onDismissRequest = { openGroupId = null }) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            g.name,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { renaming = RenameTarget.Group(g.id, g.name) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Renommer le groupe")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ModuleGrid(Modifier.heightIn(max = 480.dp), padding = PaddingValues(4.dp)) {
                        items(g.moduleIds, key = { it }) { id ->
                            val m = moduleById(id) ?: return@items
                            SimpleModuleTile(
                                module = m,
                                name = layout.nameOf(m),
                                onClick = { openGroupId = null; onOpen(m) },
                                menu = { close ->
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        close(); renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Sortir du groupe") }, onClick = {
                                        close(); ModulesLayoutStore.removeFromGroup(g.id, m.id)
                                    })
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    renaming?.let { target ->
        RenameDialog(
            initial = when (target) {
                is RenameTarget.Module -> target.current
                is RenameTarget.Group -> target.current
            },
            hint = if (target is RenameTarget.Module) "Laisse vide pour revenir à « ${target.module.title} »" else null,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                when (target) {
                    is RenameTarget.Module -> ModulesLayoutStore.renameModule(target.module.id, name)
                    is RenameTarget.Group -> ModulesLayoutStore.renameGroup(target.id, name)
                }
                renaming = null
            },
        )
    }
}

private fun hoverKeyFor(key: String, offset: Offset, bounds: Map<String, Rect>, layout: ModulesLayout): String? {
    val r = bounds[key] ?: return null
    val center = r.center + offset
    return layout.items.map { it.key }.firstOrNull { it != key && bounds[it]?.contains(center) == true }
}

@Composable
private fun ModuleGrid(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxWidth(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun TileCard(highlighted: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f).scale(if (highlighted) 1.06f else 1f).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = TileGray, contentColor = TileContent),
        border = if (highlighted) BorderStroke(3.dp, Glow) else null,
    ) { content() }
}

@Composable
private fun TileLabel(name: String, icon: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.height(10.dp))
        Text(name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Aperçu d'un groupe : les icônes de ses 4 premiers modules en grille 2×2. */
@Composable
private fun GroupIcons(moduleIds: List<String>) {
    val icons = moduleIds.mapNotNull { moduleById(it)?.icon }.take(4)
    Surface(shape = RoundedCornerShape(14.dp), color = NightBlue.copy(alpha = 0.18f)) {
        Column(Modifier.padding(6.dp)) {
            icons.chunked(2).forEach { row ->
                Row {
                    row.forEach { Icon(it, contentDescription = null, modifier = Modifier.padding(2.dp).size(22.dp), tint = TileContent) }
                }
            }
        }
    }
}

/** Tuile de module avec appui court (ouvrir) et appui long (menu). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SimpleModuleTile(
    module: AppModule,
    name: String,
    onClick: () -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box {
        Card(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).combinedClickable(
                onClick = onClick,
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); expanded = true },
            ),
            colors = CardDefaults.cardColors(containerColor = TileGray, contentColor = TileContent),
        ) {
            TileLabel(name) { Icon(module.icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = TileContent) }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
    }
}

@Composable
private fun RenameDialog(initial: String, hint: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Nom") })
                if (hint != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(hint, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
