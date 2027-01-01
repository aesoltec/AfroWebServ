package com.aesoltec.afrowebserv.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class AfroUiPalette(
    val isDark: Boolean,
    val isAmoledSunlight: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val textInk: Color,
    val textMuted: Color,
    val success: Color,
    val successContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val topBarContainer: Color,
    val navBarContainer: Color,
    val cardBorderWidth: Dp
)

val LightAfroPalette = AfroUiPalette(
    isDark = false,
    isAmoledSunlight = false,
    background = AfroBackground,
    surface = AfroSurface,
    surfaceVariant = AfroSurfaceVariant,
    outline = AfroOutline,
    primary = AfroGreenPrimary,
    primaryContainer = AfroGreenContainer,
    onPrimary = Color.White,
    secondary = AfroGoldSecondary,
    secondaryContainer = AfroGoldContainer,
    textInk = AfroTextInk,
    textMuted = AfroTextMuted,
    success = AfroSuccess,
    successContainer = AfroSuccessContainer,
    info = AfroInfo,
    infoContainer = AfroInfoContainer,
    error = AfroError,
    errorContainer = AfroErrorContainer,
    topBarContainer = AfroGreenPrimary,
    navBarContainer = Color.White,
    cardBorderWidth = 1.dp
)

val AmoledAfroPalette = AfroUiPalette(
    isDark = true,
    isAmoledSunlight = true,
    background = AmoledBlack,
    surface = AmoledSurface,
    surfaceVariant = AmoledSurfaceVariant,
    outline = AmoledOutline,
    primary = AmoledPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimary = Color.Black,
    secondary = AmoledSecondary,
    secondaryContainer = AmoledSecondaryContainer,
    textInk = AmoledTextInk,
    textMuted = AmoledTextMuted,
    success = AmoledSuccess,
    successContainer = AmoledSuccessContainer,
    info = AmoledInfo,
    infoContainer = AmoledInfoContainer,
    error = AmoledError,
    errorContainer = AmoledErrorContainer,
    topBarContainer = AmoledBlack,
    navBarContainer = AmoledBlack,
    cardBorderWidth = 1.5.dp
)

val DarkAfroPalette = AfroUiPalette(
    isDark = true,
    isAmoledSunlight = false,
    background = Color(0xFF0E1814),
    surface = Color(0xFF15241E),
    surfaceVariant = Color(0xFF1D322A),
    outline = Color(0xFF2C483D),
    primary = AfroGreenLight,
    primaryContainer = AfroGreenDark,
    onPrimary = Color.Black,
    secondary = AfroGoldSecondary,
    secondaryContainer = Color(0xFF3B2D00),
    textInk = Color(0xFFE4F0EB),
    textMuted = Color(0xFFA1B8AD),
    success = Color(0xFF4ADE80),
    successContainer = Color(0xFF0E331F),
    info = Color(0xFF60A5FA),
    infoContainer = Color(0xFF0C2A47),
    error = Color(0xFFEF5350),
    errorContainer = Color(0xFF3B1212),
    topBarContainer = Color(0xFF0E1814),
    navBarContainer = Color(0xFF111D18),
    cardBorderWidth = 1.dp
)

val LocalAmoledSunlightMode = compositionLocalOf { false }
val LocalAfroPalette = compositionLocalOf { LightAfroPalette }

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

private val AmoledSunlightColorScheme = darkColorScheme(
    primary = AmoledPrimary,
    onPrimary = Color.Black,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = AmoledOnPrimaryContainer,
    secondary = AmoledSecondary,
    onSecondary = Color.Black,
    secondaryContainer = AmoledSecondaryContainer,
    onSecondaryContainer = AmoledOnSecondaryContainer,
    background = AmoledBlack,
    onBackground = AmoledTextInk,
    surface = AmoledSurface,
    onSurface = AmoledTextInk,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = AmoledTextMuted,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineStrong,
    error = AmoledError,
    onError = Color.Black,
    errorContainer = AmoledErrorContainer,
    onErrorContainer = Color.White
)

val AfroInputShape = RoundedCornerShape(12.dp)

val AfroShapes = Shapes(
    extraSmall = AfroInputShape,
    small = AfroInputShape,
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AfroWebServTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    darkTheme: Boolean = AppThemeMode.resolveIsDark(themeMode, isSystemInDarkTheme()),
    content: @Composable () -> Unit
) {
    val isAmoled = AppThemeMode.resolveIsAmoled(themeMode)
    val colorScheme = when {
        isAmoled -> AmoledSunlightColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val palette = when {
        isAmoled -> AmoledAfroPalette
        darkTheme -> DarkAfroPalette
        else -> LightAfroPalette
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = !darkTheme && !isAmoled
        }
    }

    CompositionLocalProvider(
        LocalAmoledSunlightMode provides isAmoled,
        LocalAfroPalette provides palette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AfroTypography,
            shapes = AfroShapes,
            content = content
        )
    }
}

