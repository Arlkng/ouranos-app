package com.ouranos.app.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Thème noir des notes, avec un accent doré. */
val NotesAccent = Color(0xFFFFC857)

private val NotesColors = darkColorScheme(
    primary = NotesAccent,
    onPrimary = Color(0xFF2A1E00),
    primaryContainer = Color(0xFF4A3A10),
    onPrimaryContainer = Color(0xFFFFE6A8),
    secondary = Color(0xFFCFCFCF),
    onSecondary = Color(0xFF111111),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFEDEDED),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF151515),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF2E2E2E),
)

@Composable
fun NotesTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = NotesColors, content = content)

/** Couleurs proposées pour la police et le surlignage. */
val TextColors = listOf(
    0xFFFFFFFF, 0xFF9E9E9E, 0xFFFF5252, 0xFFFF9800, 0xFFFFEB3B, 0xFF69F0AE,
    0xFF40C4FF, 0xFF448AFF, 0xFFB388FF, 0xFFFF80AB,
)
val HighlightColors = listOf(
    0x99FFEB3B, 0x9969F0AE, 0x9940C4FF, 0x99FF80AB, 0x99FF9800, 0x99B388FF,
)
val TextSizes = listOf("Petit" to 0.85, "Normal" to 1.0, "Grand" to 1.3, "Très grand" to 1.6, "Titre" to 2.0)
