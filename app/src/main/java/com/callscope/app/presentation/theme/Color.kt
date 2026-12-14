package com.callscope.app.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * CALLY Monochrome & Cobalt Design Palette (Airy One UI / Apple Health inspired):
 * - Light: Cool off-white canvas (#F5F6FA), pure white borderless cards (#FFFFFF),
 *   near-black text (#111318), and vivid Cobalt Blue (#1D5EFF) interactive accents.
 * - Dark: True OLED pitch-black canvas (#000000), neutral dark graphite cards (#14161B),
 *   soft charcoal pills (#1E2129), crisp white text (#F8FAFC), and luminous Cobalt (#5C8DFF).
 */
object CallScopePalette {
    val LightScheme = lightColorScheme(
        primary = Color(0xFF1D5EFF),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE3ECFF),
        onPrimaryContainer = Color(0xFF0A2463),
        secondary = Color(0xFF4F46E5),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFECEBFF),
        onSecondaryContainer = Color(0xFF1E1B5E),
        tertiary = Color(0xFF0F172A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE8ECF5),
        onTertiaryContainer = Color(0xFF111827),
        background = Color(0xFFF5F6FA),
        onBackground = Color(0xFF111318),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111318),
        surfaceVariant = Color(0xFFEBEEF5),
        onSurfaceVariant = Color(0xFF5F6676),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF8F9FC),
        surfaceContainer = Color(0xFFF0F2F7),
        surfaceContainerHigh = Color(0xFFE7EBF3),
        surfaceContainerHighest = Color(0xFFDDE2EC),
        outline = Color(0xFFCBD2DF),
        outlineVariant = Color(0xFFE2E6EF),
        error = Color(0xFFE11D48),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFE4E8),
        onErrorContainer = Color(0xFF881337),
    )

    val DarkScheme = darkColorScheme(
        primary = Color(0xFF5C8DFF),
        onPrimary = Color(0xFF04143D),
        primaryContainer = Color(0xFF17274F),
        onPrimaryContainer = Color(0xFFDCE6FF),
        secondary = Color(0xFF818CF8),
        onSecondary = Color(0xFF111442),
        secondaryContainer = Color(0xFF1F2347),
        onSecondaryContainer = Color(0xFFE0E4FF),
        tertiary = Color(0xFF93B4FF),
        onTertiary = Color(0xFF071B45),
        tertiaryContainer = Color(0xFF1B1E26),
        onTertiaryContainer = Color(0xFFF8FAFC),
        background = Color(0xFF000000),
        onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF14161B),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF1E2129),
        onSurfaceVariant = Color(0xFF9CA3AF),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF0D0F14),
        surfaceContainer = Color(0xFF14161B),
        surfaceContainerHigh = Color(0xFF1E2129),
        surfaceContainerHighest = Color(0xFF282C37),
        outline = Color(0xFF333846),
        outlineVariant = Color(0xFF232733),
        error = Color(0xFFFB7185),
        onError = Color(0xFF4C0519),
        errorContainer = Color(0xFF4C1120),
        onErrorContainer = Color(0xFFFFE4E8),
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
    incoming = Color(0xFF16A34A),
    outgoing = Color(0xFF1D5EFF),
    missed = Color(0xFFE11D48),
    rejected = Color(0xFFD97706),
    blocked = Color(0xFF6B7280),
    highlight = Color(0xFFBFD3FF),
    heroContainer = Color(0xFF12151C),
    heroOnContainer = Color(0xFFF8FAFC),
    subtleText = Color(0xFF6B7280),
)

val DarkSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF34D399),
    outgoing = Color(0xFF5C8DFF),
    missed = Color(0xFFFB7185),
    rejected = Color(0xFFFBBF24),
    blocked = Color(0xFF9CA3AF),
    highlight = Color(0xFF93B4FF),
    heroContainer = Color(0xFF121826),
    heroOnContainer = Color(0xFFF8FAFC),
    subtleText = Color(0xFF9CA3AF),
)
