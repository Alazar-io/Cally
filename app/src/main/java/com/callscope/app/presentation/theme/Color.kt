package com.callscope.app.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

object CallScopePalette {
    val LightScheme = lightColorScheme(
        primary = Color(0xFF155E75),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD5EFF7),
        onPrimaryContainer = Color(0xFF062936),
        secondary = Color(0xFF475569),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2E8F0),
        onSecondaryContainer = Color(0xFF1E293B),
        tertiary = Color(0xFF0F766E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFCCFBF1),
        onTertiaryContainer = Color(0xFF042F2E),
        background = Color(0xFFF6F8FA),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFEDF2F7),
        onSurfaceVariant = Color(0xFF475569),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0),
        error = Color(0xFFB91C1C),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )

    val DarkScheme = darkColorScheme(
        primary = Color(0xFF67D4EF),
        onPrimary = Color(0xFF003544),
        primaryContainer = Color(0xFF0D4D62),
        onPrimaryContainer = Color(0xFFCDEFF9),
        secondary = Color(0xFF94A3B8),
        onSecondary = Color(0xFF1E293B),
        secondaryContainer = Color(0xFF283445),
        onSecondaryContainer = Color(0xFFE2E8F0),
        tertiary = Color(0xFF5EEAD4),
        onTertiary = Color(0xFF042F2E),
        tertiaryContainer = Color(0xFF115E59),
        onTertiaryContainer = Color(0xFFCCFBF1),
        background = Color(0xFF0B1116),
        onBackground = Color(0xFFE2E8F0),
        surface = Color(0xFF131B22),
        onSurface = Color(0xFFE2E8F0),
        surfaceVariant = Color(0xFF1E2933),
        onSurfaceVariant = Color(0xFF94A3B8),
        outline = Color(0xFF334155),
        outlineVariant = Color(0xFF22303D),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF7F1D1D),
        errorContainer = Color(0xFF7F1D1D),
        onErrorContainer = Color(0xFFFEE2E2),
    )
}

data class SemanticCallColors(
    val incoming: Color,
    val outgoing: Color,
    val missed: Color,
    val rejected: Color,
    val blocked: Color,
)

val LightSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF0F766E),
    outgoing = Color(0xFF155E75),
    missed = Color(0xFFB91C1C),
    rejected = Color(0xFFB45309),
    blocked = Color(0xFF64748B),
)

val DarkSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF5EEAD4),
    outgoing = Color(0xFF67D4EF),
    missed = Color(0xFFFCA5A5),
    rejected = Color(0xFFFCD34D),
    blocked = Color(0xFF94A3B8),
)
