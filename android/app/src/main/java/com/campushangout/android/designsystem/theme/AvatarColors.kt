package com.campushangout.android.designsystem.theme

import androidx.compose.ui.graphics.Color

/** Avatar fill and text color for a profile color index (1..4, chosen in Edit profile). */
fun avatarColors(index: Int): Pair<Color, Color> = when (index) {
    2 -> BlueGray to Ink
    3 -> Gray300 to Ink
    4 -> CauBlue to White
    else -> LightBlue to Ink
}

/** The fill alone, for color pickers. */
fun avatarColor(index: Int): Color = avatarColors(index).first

const val AVATAR_COLOR_COUNT = 4
