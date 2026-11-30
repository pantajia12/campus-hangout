package com.campushangout.android.designsystem.theme

import androidx.compose.ui.graphics.Color

// Palette chosen by the team (coolors.co/2155a4-8ba5cd-c0cde1-f5f5f5-bebebe-878787-191919-d72638).
// CAU Blue is the brand color, kept for the main action on a screen and links. To keep the app from
// feeling cold, selections and quiet surfaces use the neutrals (Ink, Background), and the one warm
// color (Red) marks what is new or personal: unread badges, new Knocks, an avatar color.
// Screens use MaterialTheme.colorScheme roles or ChTheme.colors, never these values directly.

/** CAU Blue: primary actions, selected states, links. */
internal val CauBlue = Color(0xFF2155A4)

/** Blue gray: secondary accents and one avatar color. */
internal val BlueGray = Color(0xFF8BA5CD)

/** Light blue: quiet containers, the selected tab pill, badges. */
internal val LightBlue = Color(0xFFC0CDE1)

/** App background. Cards and sheets are white on top of it. */
internal val Background = Color(0xFFF5F5F5)

/** Dividers and card outlines. */
internal val Gray300 = Color(0xFFBEBEBE)

/** Placeholders, disabled text, field borders (3.6:1 on white, enough for borders and hints). */
internal val Gray500 = Color(0xFF878787)

/** Main text. */
internal val Ink = Color(0xFF191919)

/** Errors and destructive actions (leave, cancel a hangout, log out), and the warm accent for badges. */
internal val Red = Color(0xFFD72638)

internal val White = Color(0xFFFFFFFF)

// Secondary text. #878787 is too light for small body text (3.6:1 on white, below the 4.5:1
// readability guideline), so supporting text uses a darker step of the same gray.
internal val Gray700 = Color(0xFF5E5E5E)

/** Very light red behind error messages. */
internal val RedLight = Color(0xFFFBE9EB)
