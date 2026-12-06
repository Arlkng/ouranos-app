package com.ouranos.app.ui

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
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
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(onMenu = openMenu, onModules = { goTo("modules") })
            }
            composable("modules") {
                ModulesScreen(onMenu = openMenu, onOpen = { nav.navigate("module/${it.id}") })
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
internal fun SkyTopBar(onMenu: () -> Unit, title: String = "Ouranos") {
    CenterAlignedTopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
    )
}

@Composable
fun HomeScreen(onMenu: () -> Unit, onModules: () -> Unit) {
    SkyBackground {
        Scaffold(containerColor = Color.Transparent, topBar = { SkyTopBar(onMenu) }) { padding ->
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
            }
        }
    }
}
