package com.ouranos.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Couleurs reprises de l'icône : bleu nuit -> indigo -> violet.
val NightBlue = Color(0xFF0E1A6E)
val Indigo = Color(0xFF2A1696)
val Violet = Color(0xFF7A22E6)
val Glow = Color(0xFFBFD7FF)

private val OuranosColors = darkColorScheme(
    primary = Color(0xFFB9A4FF),
    onPrimary = Color(0xFF1E0F5C),
    primaryContainer = Color(0xFF4B2BB8),
    onPrimaryContainer = Color(0xFFEDE6FF),
    secondary = Glow,
    onSecondary = Color(0xFF0E1A6E),
    secondaryContainer = Color(0xFF2B3A9E),
    onSecondaryContainer = Color(0xFFE2E8FF),
    background = Color(0xFF0B1250),
    onBackground = Color(0xFFECEBFF),
    surface = Color(0xFF14185E),
    onSurface = Color(0xFFECEBFF),
    surfaceVariant = Color(0xFF2A2C7A),
    onSurfaceVariant = Color(0xFFCAC8EE),
    surfaceContainer = Color(0xFF1A1C68),
    surfaceContainerHigh = Color(0xFF222476),
    surfaceContainerHighest = Color(0xFF2A2C84),
    surfaceContainerLow = Color(0xFF161A62),
    surfaceContainerLowest = Color(0xFF0E1250),
    outline = Color(0xFF8A86C8),
    outlineVariant = Color(0xFF3E3D8A),
)

@Composable
fun OuranosTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = OuranosColors, content = content)
}

/** Fond dégradé de l'icône, utilisé derrière les écrans. */
val SkyGradient = Brush.linearGradient(listOf(NightBlue, Indigo, Violet))

@Composable
fun SkyBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(SkyGradient)) { content() }
}
