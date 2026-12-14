package com.callscope.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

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
