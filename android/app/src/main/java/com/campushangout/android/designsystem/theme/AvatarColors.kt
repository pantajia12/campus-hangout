package com.campushangout.android.designsystem.theme

import androidx.compose.ui.graphics.Color

// Avatar colors 1..4 (server field "avatarColor"). Keep in sync with the Figma avatar palette.
private val AvatarPalette = listOf(
    Blue500,
    Coral500,
    Color(0xFF2E9E78),
    Color(0xFF8C6BEA),
)

fun avatarColor(index: Int): Color = AvatarPalette[((index - 1).mod(AvatarPalette.size))]
