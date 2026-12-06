package com.ouranos.app.ui

import androidx.compose.foundation.Image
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
        // Le menu ne s'ouvre en glissant que sur l'accueil et la liste des modules.
        gesturesEnabled = route == "home" || route == "modules" || drawer.isOpen,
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
        NavHost(navController = nav, startDestination = "home") {
            composable("home") {
                HomeScreen(onMenu = openMenu, onModules = { goTo("modules") })
            }
            composable("modules") {
                ModulesScreen(modules = allModules, onMenu = openMenu, onOpen = { nav.navigate("module/${it.id}") })
            }
            allModules.forEach { module ->
                composable("module/${module.id}") {
                    module.screen { nav.popBackStack() }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkyTopBar(onMenu: () -> Unit, title: String = "Ouranos") {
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

@Composable
fun ModulesScreen(modules: List<AppModule>, onMenu: () -> Unit, onOpen: (AppModule) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = modules.filter { it.title.contains(query.trim(), ignoreCase = true) }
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(16.dp),
                )
            },
        ) { padding ->
            if (shown.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(padding).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) { Text("Aucun module ne correspond à « ${query.trim()} »", textAlign = TextAlign.Center) }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(shown, key = { it.id }) { module -> ModuleTile(module) { onOpen(module) } }
                }
            }
        }
    }
}

@Composable
private fun ModuleTile(module: AppModule, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(module.icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = Glow)
            Spacer(Modifier.height(12.dp))
            Text(module.title, style = MaterialTheme.typography.titleMedium)
            Text(module.description, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}
