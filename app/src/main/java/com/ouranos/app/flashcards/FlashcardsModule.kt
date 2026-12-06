package com.ouranos.app.flashcards

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

/** Point d'entrée du module : sa propre navigation interne. */
@Composable
fun FlashcardsModule(onExit: () -> Unit) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "decks") {
        composable("decks") {
            DecksScreen(
                onBack = onExit,
                onOpenDeck = { nav.navigate("deck/$it") },
                onOpenSettings = { nav.navigate("intervals") },
                onOpenNotif = { nav.navigate("notif") },
            )
        }
        composable("deck/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            DeckScreen(
                deckId = id,
                onBack = { nav.popBackStack() },
                onReview = { all -> nav.navigate("review/$id?all=$all") },
            )
        }
        composable(
            "review/{id}?all={all}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("all") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            ReviewScreen(
                deckId = entry.arguments?.getLong("id") ?: return@composable,
                includeAll = entry.arguments?.getBoolean("all") ?: false,
                onBack = { nav.popBackStack() },
            )
        }
        composable("notif") {
            NotifSettingsScreen(onBack = { nav.popBackStack() })
        }
        composable("intervals") {
            IntervalsScreen(onBack = { nav.popBackStack() })
        }
    }
}
