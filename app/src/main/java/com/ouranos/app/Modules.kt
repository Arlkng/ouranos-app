package com.ouranos.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Style
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.ouranos.app.ui.ComingSoonScreen

/**
 * Un module = une tuile sur l'écran d'accueil.
 * Pour ajouter un module plus tard, il suffit d'ajouter une entrée à [allModules].
 */
data class AppModule(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val screen: @Composable (onBack: () -> Unit) -> Unit,
)

val allModules: List<AppModule> = listOf(
    AppModule(
        id = "flashcards",
        title = "Flashcards",
        description = "Réviser ses fiches",
        icon = Icons.Filled.Style,
        screen = { onBack -> ComingSoonScreen(title = "Flashcards", onBack = onBack) },
    ),
)
