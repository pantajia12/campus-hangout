package com.campushangout.android.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand colors stay fixed: no Android 12+ dynamic color.
// The Figma design system defines only a light theme, so the app is always light.
// Every surfaceContainer role is set; otherwise Material falls back to its default purple tint.
private val LightColors = lightColorScheme(
    primary = Navy600,
    onPrimary = White,
    primaryContainer = Coral200,
    onPrimaryContainer = Coral900,
    secondary = Coral500,
    onSecondary = Coral900,
    secondaryContainer = Coral50,
    onSecondaryContainer = Coral900,
    tertiary = Navy800,
    onTertiary = White,
    tertiaryContainer = Sky50,
    onTertiaryContainer = Navy800,
    background = Sky50,
    onBackground = Ink900,
    surface = White,
    onSurface = Ink900,
    surfaceVariant = Sky50,
    onSurfaceVariant = Ink700,
    surfaceTint = Navy600,
    surfaceDim = Sky50,
    surfaceBright = White,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = Ink100,
    outline = Ink700,
    outlineVariant = Ink300,
    error = Red600,
    onError = White,
    errorContainer = Red50,
    onErrorContainer = Red600,
    inverseSurface = Ink800,
    inverseOnSurface = White,
    inversePrimary = Coral200,
    scrim = Color.Black,
)

/** Colors the Material roles do not cover. */
@Immutable
data class ChColors(
    val roomCard: Color = Coral50,
    val roomCardBorder: Color = Coral200,
    val textMuted: Color = Ink500,
    val textAccent: Color = Coral900,
    val quiet: Color = Sky50,
    val success: Color = Navy600,
)

val LocalChColors = staticCompositionLocalOf { ChColors() }

@Composable
fun CampusHangoutTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChColors provides ChColors()) {
        MaterialTheme(
            colorScheme = LightColors,
            typography = CampusHangoutTypography,
            shapes = CampusHangoutShapes,
            content = content,
        )
    }
}

/** Shortcut: `ChTheme.colors.roomCard`. */
object ChTheme {
    val colors: ChColors
        @Composable get() = LocalChColors.current
}
