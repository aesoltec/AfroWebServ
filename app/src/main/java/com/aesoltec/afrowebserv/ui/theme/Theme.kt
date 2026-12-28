package com.aesoltec.afrowebserv.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = AfroGreenPrimary,
    onPrimary = Color.White,
    primaryContainer = AfroGreenContainer,
    onPrimaryContainer = AfroOnGreenContainer,
    secondary = AfroGoldSecondary,
    onSecondary = Color.White,
    secondaryContainer = AfroGoldContainer,
    onSecondaryContainer = AfroOnGoldContainer,
    background = AfroBackground,
    onBackground = AfroTextInk,
    surface = AfroSurface,
    onSurface = AfroTextInk,
    surfaceVariant = AfroSurfaceVariant,
    onSurfaceVariant = AfroTextMuted,
    outline = AfroOutline,
    error = AfroError,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = AfroGreenLight,
    onPrimary = Color.Black,
    primaryContainer = AfroGreenDark,
    onPrimaryContainer = AfroGreenContainer,
    secondary = AfroGoldSecondary,
    onSecondary = Color.Black,
    background = Color(0xFF0E1814),
    onBackground = Color(0xFFE4F0EB),
    surface = Color(0xFF15241E),
    onSurface = Color(0xFFE4F0EB),
    surfaceVariant = Color(0xFF1D322A),
    onSurfaceVariant = Color(0xFFA1B8AD),
    outline = Color(0xFF2C483D),
    error = Color(0xFFEF5350),
    onError = Color.Black
)

@Composable
fun AfroWebServTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AfroTypography,
        content = content
    )
}
