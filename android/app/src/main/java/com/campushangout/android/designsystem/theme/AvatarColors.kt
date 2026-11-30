package com.campushangout.android.designsystem.theme

import androidx.compose.ui.graphics.Color

/** Avatar fill and text color for a profile color index (1..4, chosen in Edit profile). */
fun avatarColors(index: Int): Pair<Color, Color> = when (index) {
    // A warm and a dark color next to the blues, so lists of people do not look all blue.
    2 -> Red to White
    3 -> BlueGray to Ink
    4 -> Ink to White
    else -> CauBlue to White
}

/** The fill alone, for color pickers. */
fun avatarColor(index: Int): Color = avatarColors(index).first

const val AVATAR_COLOR_COUNT = 4
