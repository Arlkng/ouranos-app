package com.ouranos.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Description
import com.ouranos.app.notes.NotesSection
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ouranos.app.AppModule
import com.ouranos.app.R
import com.ouranos.app.allModules
import com.ouranos.app.ui.theme.Glow
import com.ouranos.app.ui.theme.SkyBackground
import kotlinx.coroutines.launch

@Composable
fun OuranosApp() {
    val nav = rememberNavController()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val openMenu: () -> Unit = { scope.launch { drawer.open() } }

    fun goTo(dest: String) {
        scope.launch { drawer.close() }
        if (route == dest) return
        nav.navigate(dest) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = false }
            launchSingleTop = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Le glissement natif (très sensible, sur tout l'écran) ne sert qu'à refermer le menu.
        // L'ouverture au doigt se fait par la bande au bord gauche, plus bas.
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                // Retour système quand le menu latéral est ouvert : on revient à l'accueil.
                // Placé dans le menu pour passer avant la fermeture simple du menu.
                BackHandler(enabled = drawer.isOpen) { goTo("home") }
                Text(
                    "Ouranos",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                )
                HorizontalDivider(Modifier.padding(bottom = 8.dp))
                NavigationDrawerItem(
                    label = { Text("Accueil") },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    selected = route == "home",
                    onClick = { goTo("home") },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Modules") },
                    icon = { Icon(Icons.Filled.Apps, contentDescription = null) },
                    selected = route == "modules",
                    onClick = { goTo("modules") },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Notes") },
                    icon = { Icon(Icons.Filled.Description, contentDescription = null) },
                    selected = route == "notes",
                    onClick = { goTo("notes") },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    onMenu = openMenu,
                    onModules = { goTo("modules") },
                    onOpenModule = { id -> RecentModules.opened(id); nav.navigate("module/$id") },
                    onPreferences = { nav.navigate("preferences") },
                )
            }
            composable("preferences") {
                PreferencesScreen(onBack = { nav.popBackStack() })
            }
            composable("modules") {
                ModulesScreen(onMenu = openMenu, onOpen = { RecentModules.opened(it.id); nav.navigate("module/${it.id}") })
            }
            composable("notes") {
                NotesSection(onMenu = openMenu)
            }
            allModules.forEach { module ->
                composable("module/${module.id}") {
                    module.screen { nav.popBackStack() }
                }
            }
        }
        if (route == "home" || route == "modules") {
            EdgeSwipeOpener(onOpen = openMenu)
        }
        }
    }
}

/**
 * Bande fine au bord gauche de l'écran : il faut partir du bord et glisser franchement
 * vers la droite pour ouvrir le menu.
 */
@Composable
private fun EdgeSwipeOpener(onOpen: () -> Unit) {
    val density = LocalDensity.current
    val threshold = with(density) { 90.dp.toPx() }
    Box(
        Modifier
            .fillMaxHeight()
            .width(20.dp)
            .pointerInput(Unit) {
                var total = 0f
                var opened = false
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f; opened = false },
                    onHorizontalDrag = { change, amount ->
                        total += amount
                        if (!opened && total > threshold) {
                            opened = true
                            change.consume()
                            onOpen()
                        }
                    },
                )
            },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SkyTopBar(onMenu: () -> Unit, title: String = "Ouranos", actions: @Composable () -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
    )
}

@Composable
fun HomeScreen(onMenu: () -> Unit, onModules: () -> Unit, onOpenModule: (String) -> Unit, onPreferences: () -> Unit) {
    var topMenu by remember { mutableStateOf(false) }
    val recent by RecentModules.ids.collectAsState()
    val layout by ModulesLayoutStore.state.collectAsState()
    var showAbout by rememberSaveable { mutableStateOf(false) }
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    SkyBackground {
        Scaffold(containerColor = Color.Transparent, topBar = {
            SkyTopBar(onMenu) {
                Box {
                    IconButton(onClick = { topMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Options") }
                    if (topMenu) DropdownMenu(expanded = true, onDismissRequest = { topMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Préférences") },
                            leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                            onClick = { topMenu = false; onPreferences() },
                        )
                        DropdownMenuItem(
                            text = { Text("À propos") },
                            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                            onClick = { topMenu = false; showAbout = true },
                        )
                    }
                }
            }
        }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(260.dp),
                )
                Text(
                    "Bienvenue",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Glow,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                FilledTonalButton(onClick = onModules) {
                    Icon(Icons.Filled.Apps, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Voir les modules")
                }
                val recentModules = recent.filter { it in layout.installedIds }.mapNotNull { id -> allModules.find { it.id == id } }
                if (recentModules.isNotEmpty()) {
                    Spacer(Modifier.height(32.dp))
                    Text("Ouverts récemment", style = MaterialTheme.typography.titleSmall, color = Glow)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        recentModules.forEach { m ->
                            val bg = layout.colors["m:${m.id}"]?.let { Color(it.toInt()) } ?: TileGray
                            val fg = if (bg.luminance() > 0.45f) Color(0xFF15183F) else Color.White
                            Card(
                                onClick = { onOpenModule(m.id) },
                                colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
                                modifier = Modifier.weight(1f).aspectRatio(1f),
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(m.icon, contentDescription = null, tint = fg, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        layout.names[m.id] ?: m.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        // Garde des tuiles de même taille s'il y en a moins de 3.
                        repeat(3 - recentModules.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(72.dp))
        },
        title = { Text("À propos d'Ouranos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Version $version")
                Text("Appli personnelle multifonction : flashcards, calculs médicaux et conversions, organisés en modules.")
                Text("Toutes les données restent sur ce téléphone.")
                Text(
                    "Les calculs médicaux sont une aide et ne remplacent pas le jugement clinique.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
