package com.campushangout.android.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.campushangout.android.di.AppContainer

/** Gives screens access to repositories and the session without passing them through every function. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is not provided. Wrap the UI in CompositionLocalProvider(LocalAppContainer provides ...)")
}
