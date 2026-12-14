package com.callscope.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E5B70),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2ECF6),
    onPrimaryContainer = Color(0xFF0A2A36),
    secondary = Color(0xFF4B626B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCEE6F0),
    onSecondaryContainer = Color(0xFF11262E),
    background = Color(0xFFF7F9FA),
    onBackground = Color(0xFF171C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171C1E),
    surfaceVariant = Color(0xFFE7EDF0),
    onSurfaceVariant = Color(0xFF424B4F),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CD0E8),
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF0E4B5E),
    onPrimaryContainer = Color(0xFFD2ECF6),
    secondary = Color(0xFFB2CAD4),
    onSecondary = Color(0xFF1D333B),
    secondaryContainer = Color(0xFF334952),
    onSecondaryContainer = Color(0xFFCEE6F0),
    background = Color(0xFF101416),
    onBackground = Color(0xFFE1E6E9),
    surface = Color(0xFF171C1E),
    onSurface = Color(0xFFE1E6E9),
    surfaceVariant = Color(0xFF283034),
    onSurfaceVariant = Color(0xFFC0C9CD),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

@Composable
fun CallScopeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
