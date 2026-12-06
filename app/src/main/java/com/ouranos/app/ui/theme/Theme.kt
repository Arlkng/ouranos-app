package com.ouranos.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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

// Mode sombre : mêmes accents, fonds presque noirs.
private val OuranosDarkColors = OuranosColors.copy(
    background = Color(0xFF050611),
    surface = Color(0xFF0D0E1C),
    surfaceVariant = Color(0xFF1B1C30),
    surfaceContainer = Color(0xFF111226),
    surfaceContainerHigh = Color(0xFF17182E),
    surfaceContainerHighest = Color(0xFF1D1E36),
    surfaceContainerLow = Color(0xFF0B0C1C),
    surfaceContainerLowest = Color(0xFF050611),
    primaryContainer = Color(0xFF2E1F73),
)

@Composable
fun OuranosTheme(content: @Composable () -> Unit) {
    val dark = com.ouranos.app.ui.AppPrefs.style.collectAsState().value.dark
    MaterialTheme(colorScheme = if (dark) OuranosDarkColors else OuranosColors, content = content)
}

/** Fond dégradé de l'icône, utilisé derrière les écrans. */
val SkyGradient = Brush.linearGradient(listOf(NightBlue, Indigo, Violet))
val NightGradient = Brush.linearGradient(listOf(Color(0xFF03040C), Color(0xFF0A0A1F), Color(0xFF1A0E3A)))

@Composable
fun SkyBackground(content: @Composable () -> Unit) {
    val dark = com.ouranos.app.ui.AppPrefs.style.collectAsState().value.dark
    Box(Modifier.fillMaxSize().background(if (dark) NightGradient else SkyGradient)) { content() }
}
