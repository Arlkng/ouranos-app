package com.ouranos.app.repcount

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palette sportive de RepCount : fond sombre, bleus électriques.
private val RepCountColors = darkColorScheme(
    primary = Color(0xFF3DA9FC),
    onPrimary = Color(0xFF001E33),
    primaryContainer = Color(0xFF0B3D66),
    onPrimaryContainer = Color(0xFFCDE6FF),
    secondary = Color(0xFF5CE1E6),
    onSecondary = Color(0xFF00282A),
    secondaryContainer = Color(0xFF12364A),
    onSecondaryContainer = Color(0xFFCFF4FF),
    tertiary = Color(0xFF7AA2FF),
    background = Color(0xFF070B14),
    onBackground = Color(0xFFE4ECF7),
    surface = Color(0xFF070B14),
    onSurface = Color(0xFFE4ECF7),
    surfaceVariant = Color(0xFF16233A),
    onSurfaceVariant = Color(0xFFA9BBD4),
    surfaceContainerLowest = Color(0xFF05080F),
    surfaceContainerLow = Color(0xFF0C1322),
    surfaceContainer = Color(0xFF101A2C),
    surfaceContainerHigh = Color(0xFF142035),
    surfaceContainerHighest = Color(0xFF19273F),
    outline = Color(0xFF4A6286),
    outlineVariant = Color(0xFF213350),
)

@Composable
fun RepCountTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = RepCountColors, content = content)
