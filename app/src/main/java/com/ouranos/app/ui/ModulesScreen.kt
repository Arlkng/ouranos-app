package com.ouranos.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.isActive
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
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

/** Couleur de texte lisible sur un fond donné. */
private fun contentFor(bg: Color): Color = if (bg.luminance() > 0.45f) TileContent else Color.White

private fun ModulesLayout.colorOf(key: String): Color = colors[key]?.let { Color(it.toInt()) } ?: TileGray

private fun moduleById(id: String): AppModule? = allModules.find { it.id == id }
private fun ModulesLayout.nameOf(m: AppModule) = names[m.id] ?: m.title

/** Tri alphabétique français (sans tenir compte des majuscules ni des accents). */
private val frenchOrder = java.text.Collator.getInstance(java.util.Locale.FRENCH).apply { strength = java.text.Collator.PRIMARY }

private fun ModulesLayout.nameOfId(id: String) = moduleById(id)?.let { nameOf(it) } ?: id

/** Groupes d'abord (par ordre alphabétique), puis modules seuls (par ordre alphabétique). */
private fun ModulesLayout.sortedItems(): List<LayoutItem> =
    topItems.filterIsInstance<GroupItem>().sortedWith(compareBy(frenchOrder) { it.name }) +
        topItems.filterIsInstance<ModuleItem>().sortedWith(compareBy(frenchOrder) { nameOfId(it.moduleId) })

private fun ModulesLayout.sortedIds(ids: List<String>) = ids.sortedWith(compareBy(frenchOrder) { nameOfId(it) })

/** Ce qu'on est en train de renommer. */
/** Tuile dont on choisit la couleur : clé + nom affiché. */
private data class ColorTarget(val key: String, val name: String)

private sealed interface RenameTarget {
    data class Module(val module: AppModule, val current: String) : RenameTarget
    data class Group(val id: Long, val current: String) : RenameTarget
}

/** Ce qu'on déplace vers un autre groupe. */
private sealed interface MoveTarget {
    val name: String
    data class Module(val moduleId: String, override val name: String) : MoveTarget
    data class Group(val id: Long, override val name: String) : MoveTarget
}

@Composable
fun ModulesScreen(onMenu: () -> Unit, onOpen: (AppModule) -> Unit) {
    val style by AppPrefs.style.collectAsState()
    CompositionLocalProvider(LocalModuleStyle provides style) { ModulesContent(onMenu, onOpen) }
}

@Composable
private fun ModulesContent(onMenu: () -> Unit, onOpen: (AppModule) -> Unit) {
    val layout by ModulesLayoutStore.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var openGroupId by rememberSaveable { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<RenameTarget?>(null) }
    var coloring by remember { mutableStateOf<ColorTarget?>(null) }
    var moving by remember { mutableStateOf<MoveTarget?>(null) }
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    val hasNew = allModules.any { it.id !in layout.known }

    // État du glisser-déposer
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    // Centre de la tuile au début du glisser, et distance défilée depuis.
    var dragStart by remember { mutableStateOf(Offset.Zero) }
    var scrolled by remember { mutableFloatStateOf(0f) }
    var gridBounds by remember { mutableStateOf(Rect.Zero) }
    val gridState = rememberLazyGridState()
    val edgePx = with(LocalDensity.current) { 96.dp.toPx() }
    var menuKey by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val hoverKey: String? = dragKey?.let { k -> hoverKeyFor(k, dragStart + dragOffset, bounds, layout) }

    // Défilement automatique quand la tuile glissée approche du haut ou du bas de la liste.
    LaunchedEffect(dragKey) {
        if (dragKey == null) return@LaunchedEffect
        while (isActive) {
            val y = dragStart.y + dragOffset.y
            val speed = when {
                gridBounds.height <= 0f -> 0f
                y < gridBounds.top + edgePx -> -30f * ((gridBounds.top + edgePx - y) / edgePx).coerceIn(0.15f, 1f)
                y > gridBounds.bottom - edgePx -> 30f * ((y - (gridBounds.bottom - edgePx)) / edgePx).coerceIn(0.15f, 1f)
                else -> 0f
            }
            if (speed != 0f) scrolled += gridState.scrollBy(speed)
            withFrameNanos { }
        }
    }

    SkyBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                SkyTopBar(onMenu, "Modules") {
                    IconButton(onClick = { showLibrary = true }) {
                        BadgedBox(badge = { if (hasNew) Badge() }) {
                            Icon(Icons.Filled.Add, contentDescription = "Ajouter des modules")
                        }
                    }
                }
            },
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
                    .sortedWith(compareBy(frenchOrder) { layout.nameOf(it) })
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
                                color = layout.colorOf("m:${m.id}"),
                                onClick = { onOpen(m) },
                                menu = { close ->
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        close(); renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Couleur") }, onClick = {
                                        close(); coloring = ColorTarget("m:${m.id}", layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Retirer de ce téléphone") }, onClick = {
                                        close(); ModulesLayoutStore.removeModule(m.id)
                                    })
                                },
                            )
                        }
                    }
                }
                return@Scaffold
            }

            if (layout.items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Aucun module pour l'instant", style = MaterialTheme.typography.titleMedium, color = Glow)
                        Spacer(Modifier.height(8.dp))
                        Text("Appuie sur + en haut à droite pour en ajouter.", textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        androidx.compose.material3.FilledTonalButton(onClick = { showLibrary = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Ajouter des modules")
                        }
                    }
                }
                return@Scaffold
            }

            ModuleGrid(
                Modifier.padding(padding).onGloballyPositioned { gridBounds = it.boundsInRoot() },
                state = gridState,
            ) {
                items(layout.sortedItems(), key = { it.key }) { item ->
                    val dragging = dragKey == item.key
                    // Garde la tuile glissée en vie même si elle sort de l'écran pendant le défilement.
                    val pinnable = LocalPinnableContainer.current
                    DisposableEffect(dragging) {
                        val handle = if (dragging) pinnable?.pin() else null
                        onDispose { handle?.release() }
                    }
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
                                        dragStart = bounds[item.key]?.center ?: Offset.Zero
                                        scrolled = 0f
                                        dragKey = item.key
                                        dragOffset = Offset.Zero
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        moved += amount.getDistance()
                                        dragOffset += amount
                                    },
                                    onDragEnd = {
                                        val target = hoverKeyFor(item.key, dragStart + dragOffset, bounds, layout)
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
                                    translationY = dragOffset.y + scrolled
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
                                val bg = layout.colorOf(item.key)
                                TileCard(highlighted, bg, onClick = { onOpen(m) }) {
                                    TileLabel(layout.nameOf(m)) {
                                        Icon(m.icon, contentDescription = null, modifier = Modifier.size(LocalModuleStyle.current.layout.iconSize.dp), tint = contentFor(bg))
                                    }
                                }
                                if (menuKey == item.key) DropdownMenu(expanded = true, onDismissRequest = { menuKey = null }) {
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        menuKey = null; renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Couleur") }, onClick = {
                                        menuKey = null; coloring = ColorTarget(item.key, layout.nameOf(m))
                                    })
                                    if (layout.groups.isNotEmpty()) DropdownMenuItem(text = { Text("Ranger dans un groupe") }, onClick = {
                                        menuKey = null; moving = MoveTarget.Module(m.id, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Retirer de ce téléphone") }, onClick = {
                                        menuKey = null; ModulesLayoutStore.removeModule(m.id)
                                    })
                                }
                            }
                            is GroupItem -> {
                                val bg = layout.colorOf(item.key)
                                TileCard(highlighted, bg, onClick = { openGroupId = item.id }) {
                                    TileLabel(item.name) { GroupIcons(layout.allModulesOf(item.id), contentFor(bg)) }
                                }
                                if (menuKey == item.key) DropdownMenu(expanded = true, onDismissRequest = { menuKey = null }) {
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        menuKey = null; renaming = RenameTarget.Group(item.id, item.name)
                                    })
                                    DropdownMenuItem(text = { Text("Couleur") }, onClick = {
                                        menuKey = null; coloring = ColorTarget(item.key, item.name)
                                    })
                                    if (layout.groups.size > 1) DropdownMenuItem(text = { Text("Ranger dans un groupe") }, onClick = {
                                        menuKey = null; moving = MoveTarget.Group(item.id, item.name)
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
    val group = layout.group(openGroupId)
    if (openGroupId != null && group == null) openGroupId = null
    group?.let { g ->
        Dialog(onDismissRequest = { openGroupId = null }) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (g.parentId != null) {
                            IconButton(onClick = { openGroupId = g.parentId }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Groupe parent")
                            }
                        }
                        Text(
                            g.name,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { coloring = ColorTarget(g.key, g.name) }) {
                            Icon(Icons.Filled.Palette, contentDescription = "Couleur du groupe")
                        }
                        IconButton(onClick = { renaming = RenameTarget.Group(g.id, g.name) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Renommer le groupe")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ModuleGrid(Modifier.heightIn(max = 480.dp), padding = PaddingValues(4.dp)) {
                        items(layout.subGroups(g.id).sortedWith(compareBy(frenchOrder) { it.name }), key = { it.key }) { sub ->
                            SubGroupTile(
                                group = sub,
                                color = layout.colorOf(sub.key),
                                moduleIds = layout.allModulesOf(sub.id),
                                onClick = { openGroupId = sub.id },
                                menu = { close ->
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        close(); renaming = RenameTarget.Group(sub.id, sub.name)
                                    })
                                    DropdownMenuItem(text = { Text("Couleur") }, onClick = {
                                        close(); coloring = ColorTarget(sub.key, sub.name)
                                    })
                                    DropdownMenuItem(text = { Text("Déplacer vers…") }, onClick = {
                                        close(); moving = MoveTarget.Group(sub.id, sub.name)
                                    })
                                    DropdownMenuItem(text = { Text("Sortir du groupe") }, onClick = {
                                        close(); ModulesLayoutStore.moveGroup(sub.id, g.parentId)
                                    })
                                    DropdownMenuItem(text = { Text("Défaire le groupe") }, onClick = {
                                        close(); ModulesLayoutStore.ungroup(sub.id)
                                    })
                                },
                            )
                        }
                        items(layout.sortedIds(g.moduleIds), key = { it }) { id ->
                            val m = moduleById(id) ?: return@items
                            SimpleModuleTile(
                                module = m,
                                name = layout.nameOf(m),
                                color = layout.colorOf("m:${m.id}"),
                                onClick = { openGroupId = null; onOpen(m) },
                                menu = { close ->
                                    DropdownMenuItem(text = { Text("Renommer") }, onClick = {
                                        close(); renaming = RenameTarget.Module(m, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Couleur") }, onClick = {
                                        close(); coloring = ColorTarget("m:${m.id}", layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Déplacer vers…") }, onClick = {
                                        close(); moving = MoveTarget.Module(m.id, layout.nameOf(m))
                                    })
                                    DropdownMenuItem(text = { Text("Sortir du groupe") }, onClick = {
                                        close(); ModulesLayoutStore.removeFromGroup(g.id, m.id)
                                    })
                                    DropdownMenuItem(text = { Text("Retirer de ce téléphone") }, onClick = {
                                        close(); ModulesLayoutStore.removeModule(m.id)
                                    })
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLibrary) ModuleLibraryDialog(layout, onDismiss = { showLibrary = false })

    moving?.let { target ->
        MoveDialog(target, layout, onDismiss = { moving = null }) { dest ->
            when (target) {
                is MoveTarget.Module -> ModulesLayoutStore.moveModule(target.moduleId, dest)
                is MoveTarget.Group -> ModulesLayoutStore.moveGroup(target.id, dest)
            }
            moving = null
        }
    }

    coloring?.let { target ->
        ColorDialog(
            name = target.name,
            current = layout.colors[target.key],
            onDismiss = { coloring = null },
            onChoose = { argb -> ModulesLayoutStore.setColor(target.key, argb); coloring = null },
        )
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

private fun hoverKeyFor(key: String, center: Offset, bounds: Map<String, Rect>, layout: ModulesLayout): String? {
    // Un groupe ne peut être lâché que sur un autre groupe.
    return layout.topItems.map { it.key }
        .filter { !key.startsWith("g:") || it.startsWith("g:") }
        .firstOrNull { it != key && bounds[it]?.contains(center) == true }
}

@Composable
private fun ModuleGrid(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    state: androidx.compose.foundation.lazy.grid.LazyGridState = rememberLazyGridState(),
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    val layout = LocalModuleStyle.current.layout
    val gap = if (layout == ModuleLayout.GRID) 16.dp else 10.dp
    LazyVerticalGrid(
        columns = GridCells.Fixed(layout.columns),
        state = state,
        modifier = modifier.fillMaxWidth(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

@Composable
internal fun TileCard(highlighted: Boolean, color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    val style = LocalModuleStyle.current
    Card(
        shape = RoundedCornerShape(style.shape.radius.dp),
        modifier = Modifier.fillMaxWidth().aspectRatio(style.layout.aspect).scale(if (highlighted) 1.06f else 1f).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = color, contentColor = contentFor(color)),
        border = if (highlighted) BorderStroke(3.dp, Glow) else null,
    ) { content() }
}

@Composable
internal fun TileLabel(name: String, icon: @Composable () -> Unit) {
    val layout = LocalModuleStyle.current.layout
    if (layout.row) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.size(16.dp))
            Text(
                name,
                style = if (layout == ModuleLayout.CARDS) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(if (layout == ModuleLayout.COMPACT) 6.dp else 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.height(if (layout == ModuleLayout.COMPACT) 6.dp else 10.dp))
        Text(
            name,
            style = if (layout == ModuleLayout.COMPACT) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Aperçu d'un groupe : les icônes de ses 4 premiers modules en grille 2×2. */
@Composable
private fun GroupIcons(moduleIds: List<String>, tint: Color) {
    val icons = moduleIds.mapNotNull { moduleById(it)?.icon }.take(4)
    // Aperçu plus petit dans les présentations serrées, pour laisser la place au titre.
    val iconSize = when (LocalModuleStyle.current.layout) {
        ModuleLayout.GRID -> 22.dp
        ModuleLayout.CARDS -> 20.dp
        ModuleLayout.COMPACT -> 13.dp
        ModuleLayout.LIST -> 11.dp
    }
    Surface(shape = RoundedCornerShape(14.dp), color = tint.copy(alpha = 0.15f)) {
        Column(Modifier.padding(if (iconSize < 20.dp) 4.dp else 6.dp)) {
            icons.chunked(2).forEach { row ->
                Row {
                    row.forEach { Icon(it, contentDescription = null, modifier = Modifier.padding(1.dp).size(iconSize), tint = tint) }
                }
            }
        }
    }
}

/** Choix du groupe de destination (ou la page principale). */
@Composable
private fun MoveDialog(target: MoveTarget, layout: ModulesLayout, onDismiss: () -> Unit, onChoose: (Long?) -> Unit) {
    // Chemin complet d'un groupe, ex. « Médecine › Calculs ».
    fun path(g: GroupItem): String {
        val names = mutableListOf(g.name)
        var cur = layout.group(g.parentId)
        val seen = mutableSetOf(g.id)
        while (cur != null && seen.add(cur.id)) { names.add(0, cur.name); cur = layout.group(cur.parentId) }
        return names.joinToString(" › ")
    }
    val choices = layout.groups
        .filter { g -> target !is MoveTarget.Group || !layout.isInside(g.id, target.id) }
        .map { it.id to path(it) }
        .sortedWith(compareBy(frenchOrder) { it.second })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Déplacer « ${target.name} »") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "Page principale (aucun groupe)",
                    modifier = Modifier.fillMaxWidth().clickable { onChoose(null) }.padding(vertical = 12.dp),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                choices.forEach { (id, label) ->
                    Text(label, modifier = Modifier.fillMaxWidth().clickable { onChoose(id) }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Tuile d'un sous-groupe dans un groupe ouvert. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubGroupTile(
    group: GroupItem,
    color: Color,
    moduleIds: List<String>,
    onClick: () -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box {
        Card(
            shape = RoundedCornerShape(LocalModuleStyle.current.shape.radius.dp),
            modifier = Modifier.fillMaxWidth().aspectRatio(LocalModuleStyle.current.layout.aspect).combinedClickable(
                onClick = onClick,
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); expanded = true },
            ),
            colors = CardDefaults.cardColors(containerColor = color, contentColor = contentFor(color)),
        ) {
            TileLabel(group.name) { GroupIcons(moduleIds, contentFor(color)) }
        }
        if (expanded) DropdownMenu(expanded = true, onDismissRequest = { expanded = false }) { menu { expanded = false } }
    }
}

/** Tuile de module avec appui court (ouvrir) et appui long (menu). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SimpleModuleTile(
    module: AppModule,
    name: String,
    color: Color,
    onClick: () -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box {
        Card(
            shape = RoundedCornerShape(LocalModuleStyle.current.shape.radius.dp),
            modifier = Modifier.fillMaxWidth().aspectRatio(LocalModuleStyle.current.layout.aspect).combinedClickable(
                onClick = onClick,
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); expanded = true },
            ),
            colors = CardDefaults.cardColors(containerColor = color, contentColor = contentFor(color)),
        ) {
            TileLabel(name) { Icon(module.icon, contentDescription = null, modifier = Modifier.size(LocalModuleStyle.current.layout.iconSize.dp), tint = contentFor(color)) }
        }
        if (expanded) DropdownMenu(expanded = true, onDismissRequest = { expanded = false }) { menu { expanded = false } }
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

private val palette = listOf(
    0xFFA3A3A3, 0xFFFFFFFF, 0xFFF4D35E, 0xFFF28C28, 0xFFE63946, 0xFFF06292,
    0xFFB39DDB, 0xFF7A22E6, 0xFF3F51B5, 0xFF42A5F5, 0xFF26C6DA, 0xFF66BB6A,
    0xFF8D6E63, 0xFF37474F, 0xFF0E1A6E, 0xFF000000,
)

/** Choix d'une couleur de fond : palette + code hexadécimal libre. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorDialog(name: String, current: Long?, onDismiss: () -> Unit, onChoose: (Long?) -> Unit) {
    val currentArgb = current ?: 0xFFA3A3A3
    var hex by rememberSaveable { mutableStateOf(String.format("%06X", currentArgb and 0xFFFFFF)) }
    val parsedHex = hex.trim().removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Couleur de « $name »") },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEach { argb ->
                        val c = Color(argb.toInt())
                        val selected = argb == currentArgb
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(2.dp, if (selected) Glow else Color.White.copy(alpha = 0.35f), CircleShape)
                                .clickable { onChoose(if (argb == 0xFFA3A3A3) null else argb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = contentFor(c))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { v -> hex = v.uppercase().filter { it.isDigit() || it in 'A'..'F' }.take(6) },
                        prefix = { Text("#") },
                        label = { Text("Code couleur") },
                        singleLine = true,
                        isError = parsedHex == null,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(12.dp))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(parsedHex?.let { Color(it.toInt()) } ?: Color.Transparent)
                            .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = parsedHex != null, onClick = { onChoose(parsedHex) }) { Text("Appliquer le code") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onChoose(null) }) { Text("Par défaut") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        },
    )
}
