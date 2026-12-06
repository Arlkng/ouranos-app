package com.ouranos.app.notes

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

/** Section Notes du menu latéral : liste et éditeur, en thème noir. */
@Composable
fun NotesSection(onMenu: () -> Unit) {
    NotesTheme {
        val nav = rememberNavController()
        NavHost(navController = nav, startDestination = "list") {
            composable("list") {
                NotesListScreen(
                    onMenu = onMenu,
                    onOpen = { nav.navigate("edit?id=$it") },
                    onNew = { folder -> nav.navigate("edit?folder=${folder ?: -1}") },
                )
            }
            composable(
                "edit?id={id}&folder={folder}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("folder") { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: -1L
                val folder = entry.arguments?.getLong("folder") ?: -1L
                NoteEditorScreen(
                    noteId = id.takeIf { it >= 0 },
                    newFolderId = folder.takeIf { it >= 0 },
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
