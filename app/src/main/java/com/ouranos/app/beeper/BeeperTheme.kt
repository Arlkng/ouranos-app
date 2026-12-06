package com.ouranos.app.beeper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Palette sportive du Beeper : verts francs, distincte du reste de l'appli.
val SportGreen = Color(0xFF2EE87A)
val SportMint = Color(0xFF8FF0C8)
val SportLime = Color(0xFFD8F55A)

private val BeeperColors = darkColorScheme(
    primary = SportGreen,
    onPrimary = Color(0xFF00210F),
    primaryContainer = Color(0xFF0F5B33),
    onPrimaryContainer = Color(0xFFB8FFD3),
    secondary = SportLime,
    onSecondary = Color(0xFF1C2400),
    secondaryContainer = Color(0xFF1E4D2E),
    onSecondaryContainer = Color(0xFFD9FFE4),
    background = Color(0xFF04160E),
    onBackground = Color(0xFFE3FFEE),
    surface = Color(0xFF0A2418),
    onSurface = Color(0xFFE3FFEE),
    surfaceVariant = Color(0xFF17402B),
    onSurfaceVariant = Color(0xFFB4D9C3),
    surfaceContainer = Color(0xFF0E2C1E),
    surfaceContainerHigh = Color(0xFF133626),
    surfaceContainerHighest = Color(0xFF18402E),
    surfaceContainerLow = Color(0xFF0B2619),
    surfaceContainerLowest = Color(0xFF051A10),
    outline = Color(0xFF5E9C7A),
    outlineVariant = Color(0xFF285A40),
)

private val SportGradient = Brush.verticalGradient(listOf(Color(0xFF0B3A24), Color(0xFF04160E)))

@Composable
fun BeeperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BeeperColors) {
        Box(Modifier.fillMaxSize().background(SportGradient)) { content() }
    }
}
