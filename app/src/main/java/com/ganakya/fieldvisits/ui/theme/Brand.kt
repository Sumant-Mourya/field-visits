package com.ganakya.fieldvisits.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** The brand-green header behind the home and welcome screens (and the launch screen's colour). */
@Immutable
data class HeroColors(val top: Color, val bottom: Color) {
    val brush: Brush get() = Brush.verticalGradient(listOf(top, bottom))
}

@Composable
fun heroColors(): HeroColors =
    if (isSystemInDarkTheme()) {
        HeroColors(top = Color(0xFF0F3B30), bottom = Color(0xFF0B2D25))
    } else {
        HeroColors(top = Color(0xFF17614E), bottom = Color(0xFF115040))
    }

/**
 * White status-bar icons while this screen shows, for a screen whose top is brand green in both
 * themes. Screens overlap while navigation animates between them, so a count of the screens that
 * want white icons decides, rather than each one restoring what it found (which could be another
 * screen's setting).
 */
@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    val dark = isSystemInDarkTheme()
    if (view.isInEditMode) return
    DisposableEffect(view, dark) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose { }
        val controller = WindowCompat.getInsetsController(window, view)
        whiteIconRequests++
        controller.isAppearanceLightStatusBars = false
        onDispose {
            whiteIconRequests--
            if (whiteIconRequests == 0) controller.isAppearanceLightStatusBars = !dark
        }
    }
}

private var whiteIconRequests = 0
