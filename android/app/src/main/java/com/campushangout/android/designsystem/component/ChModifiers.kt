package com.campushangout.android.designsystem.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Tapping empty space clears focus, which closes the keyboard (chat, forms, search).
 * Buttons, fields and text selection handle their own taps first, so they work as before;
 * a drag (scrolling) is not a tap and keeps the keyboard open.
 */
fun Modifier.clearFocusOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    pointerInput(focusManager) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
}
