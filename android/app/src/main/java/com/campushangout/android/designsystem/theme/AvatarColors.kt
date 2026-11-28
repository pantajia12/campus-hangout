package com.campushangout.android.designsystem.theme

import androidx.compose.ui.graphics.Color

/** Avatar fill and text color for a profile color index (1..4, chosen in the profile). */
fun avatarColors(index: Int): Pair<Color, Color> = when (index) {
    2 -> Sky300 to Navy800
    3 -> Mint200 to Ink900
    4 -> Lavender200 to Ink900
    else -> Coral200 to Coral900
}

/** The fill alone, for color pickers. */
fun avatarColor(index: Int): Color = avatarColors(index).first

const val AVATAR_COLOR_COUNT = 4
