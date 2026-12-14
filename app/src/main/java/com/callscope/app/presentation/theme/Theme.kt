package com.callscope.app.presentation.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalSemanticCallColors = staticCompositionLocalOf { LightSemanticCallColors }

@Composable
fun CallScopeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val semanticColors = if (darkTheme) DarkSemanticCallColors else LightSemanticCallColors
    CompositionLocalProvider(LocalSemanticCallColors provides semanticColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) CallScopePalette.DarkScheme else CallScopePalette.LightScheme,
            typography = CallScopeTypography,
            shapes = CallScopeShapes,
            content = content,
        )
    }
}
