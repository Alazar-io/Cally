package com.callscope.app.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * CALLY Brand & Material 3 Design Palette:
 * - Light: Calm sage-tinted canvas (#F4F7F4), crisp #FFFFFF surfaces, Deep Teal (#075E63) & #138A87.
 * - Dark: Deep Midnight Navy (#081B32) canvas, Deep Teal Charcoal (#102A2C / #193A3C) hierarchy,
 *   Sapphire Blue (#78A9FF) primary actions, and Aqua Mint (#66C6B5) insight accents.
 */
object CallScopePalette {
    val LightScheme = lightColorScheme(
        primary = Color(0xFF075E63),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB8DCD5),
        onPrimaryContainer = Color(0xFF053336),
        secondary = Color(0xFF138A87),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD9EEEA),
        onSecondaryContainer = Color(0xFF0D3B39),
        tertiary = Color(0xFF1D4E89),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD9E6F7),
        onTertiaryContainer = Color(0xFF0A2444),
        background = Color(0xFFF4F7F4),
        onBackground = Color(0xFF172B2B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF172B2B),
        surfaceVariant = Color(0xFFE7EFEC),
        onSurfaceVariant = Color(0xFF566866),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7FAF7),
        surfaceContainer = Color(0xFFEFF4F1),
        surfaceContainerHigh = Color(0xFFE5ECE8),
        surfaceContainerHighest = Color(0xFFDCE5E0),
        outline = Color(0xFFB8C7C4),
        outlineVariant = Color(0xFFDCE5E2),
        error = Color(0xFFB42318),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFEE4E2),
        onErrorContainer = Color(0xFF7A271A),
    )

    val DarkScheme = darkColorScheme(
        primary = Color(0xFF78A9FF),
        onPrimary = Color(0xFF061B38),
        primaryContainer = Color(0xFF1C3F6E),
        onPrimaryContainer = Color(0xFFA9C9FF),
        secondary = Color(0xFF66C6B5),
        onSecondary = Color(0xFF052823),
        secondaryContainer = Color(0xFF193A3C),
        onSecondaryContainer = Color(0xFFB8DCD5),
        tertiary = Color(0xFFA9C9FF),
        onTertiary = Color(0xFF082246),
        tertiaryContainer = Color(0xFF193A3C),
        onTertiaryContainer = Color(0xFFF4F7FC),
        background = Color(0xFF081B32),
        onBackground = Color(0xFFF4F7FC),
        surface = Color(0xFF102A2C),
        onSurface = Color(0xFFF4F7FC),
        surfaceVariant = Color(0xFF193A3C),
        onSurfaceVariant = Color(0xFFB8DCD5),
        surfaceContainerLowest = Color(0xFF061629),
        surfaceContainerLow = Color(0xFF0D2337),
        surfaceContainer = Color(0xFF102A2C),
        surfaceContainerHigh = Color(0xFF193A3C),
        surfaceContainerHighest = Color(0xFF214A4D),
        outline = Color(0xFF396366),
        outlineVariant = Color(0xFF22474A),
        error = Color(0xFFFCA5A5),
        onError = Color(0xFF450A0A),
        errorContainer = Color(0xFF5F1820),
        onErrorContainer = Color(0xFFFEE2E2),
    )
}

data class SemanticCallColors(
    val incoming: Color,
    val outgoing: Color,
    val missed: Color,
    val rejected: Color,
    val blocked: Color,
    val highlight: Color,
    val heroContainer: Color,
    val heroOnContainer: Color,
    val subtleText: Color,
)

val LightSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF138A87),
    outgoing = Color(0xFF075E63),
    missed = Color(0xFFC0392B),
    rejected = Color(0xFFB45309),
    blocked = Color(0xFF687A78),
    highlight = Color(0xFFB8DCD5),
    heroContainer = Color(0xFF075E63),
    heroOnContainer = Color(0xFFF4F7F4),
    subtleText = Color(0xFF687A78),
)

val DarkSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF66C6B5),
    outgoing = Color(0xFF78A9FF),
    missed = Color(0xFFFCA5A5),
    rejected = Color(0xFFFCD34D),
    blocked = Color(0xFF8AA8A4),
    highlight = Color(0xFFA9C9FF),
    heroContainer = Color(0xFF133339),
    heroOnContainer = Color(0xFFF4F7FC),
    subtleText = Color(0xFF8FB6B0),
)
