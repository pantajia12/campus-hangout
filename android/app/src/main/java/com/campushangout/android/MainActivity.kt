package com.campushangout.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.campushangout.android.core.image.LocalProfileImages
import com.campushangout.android.designsystem.theme.CampusHangoutTheme
import com.campushangout.android.ui.AppRoot
import com.campushangout.android.ui.LocalAppContainer

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always light (Figma defines only a light theme), so system bar icons stay dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val container = (application as CampusHangoutApplication).container
        // Opened from a notification: remember where to go (not again after a rotation).
        if (savedInstanceState == null) container.deepLinks.handle(intent)
        // A notification tapped while the app was already open.
        addOnNewIntentListener { container.deepLinks.handle(it) }
        setContent {
            CampusHangoutTheme {
                CompositionLocalProvider(
                    LocalAppContainer provides container,
                    LocalProfileImages provides container.profileImages,
                ) {
                    AppRoot()
                }
            }
        }
    }

}
