package com.shrey.reelvault.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val bg = Color(0xFF101114)
    val surface = Color(0xFF191B20)
    val card = Color(0xFF20232A)
    val border = Color(0xFF2C3038)
    val accent = Color(0xFF8B7CFF)
    val text = Color(0xFFF5F5F7)
    val textDim = Color(0xFFA3A6B0)
    val success = Color(0xFF42B883)
    val warning = Color(0xFFF0B45A)
    val error = Color(0xFFE66C6C)
    val favorite = Color(0xFFFF5C7A)
}

private val scheme = darkColorScheme(
    primary = Palette.accent,
    onPrimary = Color(0xFF14102E),
    primaryContainer = Color(0xFF2E2860),
    onPrimaryContainer = Color(0xFFE4DFFF),
    secondary = Palette.accent,
    secondaryContainer = Color(0xFF2A2D36),
    onSecondaryContainer = Palette.text,
    background = Palette.bg,
    onBackground = Palette.text,
    surface = Palette.bg,
    onSurface = Palette.text,
    surfaceVariant = Palette.card,
    onSurfaceVariant = Palette.textDim,
    surfaceContainer = Palette.surface,
    surfaceContainerLow = Palette.surface,
    surfaceContainerHigh = Palette.card,
    surfaceContainerHighest = Color(0xFF282C34),
    outline = Palette.border,
    outlineVariant = Palette.border,
    error = Palette.error,
)

/** Dark-first (PRD 9). A light scheme can slot in here later. */
@Composable
fun ReelVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}
