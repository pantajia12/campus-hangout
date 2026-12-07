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
    primary = CauBlue,
    onPrimary = White,
    primaryContainer = LightBlue,
    onPrimaryContainer = Ink,
    // Selections and quiet containers are neutral; blue is kept for the main action.
    secondary = Ink,
    onSecondary = White,
    secondaryContainer = Background,
    onSecondaryContainer = Ink,
    // The warm accent: unread badges, new Knocks.
    tertiary = Red,
    onTertiary = White,
    tertiaryContainer = RedLight,
    onTertiaryContainer = Red,
    background = Background,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = Background,
    onSurfaceVariant = Gray700,
    surfaceTint = CauBlue,
    surfaceDim = Background,
    surfaceBright = White,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = Background,
    outline = Gray500,
    outlineVariant = Gray300,
    error = Red,
    onError = White,
    errorContainer = RedLight,
    onErrorContainer = Red,
    inverseSurface = Ink,
    inverseOnSurface = White,
    inversePrimary = LightBlue,
    scrim = Color.Black,
)

/** Colors the Material roles do not cover. */
@Immutable
data class ChColors(
    val roomCard: Color = White,
    val roomCardBorder: Color = Gray300,
    val textMuted: Color = Gray500,
    val textAccent: Color = CauBlue,
    val quiet: Color = Background,
    val success: Color = CauBlue,
    /** Selected chips, tabs and options: neutral, so blue stays for actions. */
    val selected: Color = Ink,
    val onSelected: Color = White,
    /** Counters for new things (unread messages, new Knocks). */
    val badge: Color = Red,
    val onBadge: Color = White,
    /** A soft warm wash behind people-related highlights (a new Knock). */
    val warmContainer: Color = RedLight,
    val warm: Color = Red,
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
