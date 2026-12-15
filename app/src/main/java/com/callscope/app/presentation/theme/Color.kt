package com.callscope.app.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * CALLY Design Palette:
 * - Light: Dribbble Smart-Analytics editorial aesthetic adapted to Deep Teal:
 *   Ambient soft mint backdrop (#E6F2E7 -> #F3F5F4), crisp #FFFFFF cards, Deep Forest-Teal gradients
 *   (#0B3B2B -> #215E40), signature Bright Lime-Chartreuse (#C5EE4B) active pills/highlights,
 *   Muted Sage (#8DA299), Crisp Blue (#2E8AE1 / #1566B6), Warm Amber (#E6A611), Warm Copper (#B75F26).
 * - Dark: Retained signature identity:
 *   Midnight Navy canvas (#081B32), Deep Teal Charcoal main cards (#102A2C), secondary (#193A3C),
 *   Sapphire Blue primary action (#78A9FF), Aqua Teal accent (#66C6B5), crisp ivory text (#F4F7FC / #B8DCD5).
 */
object CallScopePalette {
    val LightScheme = lightColorScheme(
        primary = Color(0xFF0C4838),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD6EAE2),
        onPrimaryContainer = Color(0xFF072D21),
        secondary = Color(0xFF8DA299),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE5ECE9),
        onSecondaryContainer = Color(0xFF192E26),
        tertiary = Color(0xFF2E8AE1),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE0EFFC),
        onTertiaryContainer = Color(0xFF1566B6),
        background = Color(0xFFF3F5F4),
        onBackground = Color(0xFF081D0F),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF081D0F),
        surfaceVariant = Color(0xFFE8ECEA),
        onSurfaceVariant = Color(0xFF5D6E66),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF8F9F8),
        surfaceContainer = Color(0xFFEEF1EF),
        surfaceContainerHigh = Color(0xFFE4E8E6),
        surfaceContainerHighest = Color(0xFFDCE1DF),
        outline = Color(0xFFC1CBC6),
        outlineVariant = Color(0xFFE1E5E3),
        error = Color(0xFFB75F26),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFBE9DF),
        onErrorContainer = Color(0xFF6B320D),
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
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val accentLime: Color,
    val onAccentLime: Color,
    val mintBackdropTop: Color,
    val navCapsuleContainer: Color,
    val navCapsuleActivePill: Color,
    val navCapsuleOnActivePill: Color,
    val subtleText: Color,
)

val LightSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF0F7B5F),
    outgoing = Color(0xFF2E8AE1),
    missed = Color(0xFFB75F26),
    rejected = Color(0xFFE6A611),
    blocked = Color(0xFF8DA299),
    highlight = Color(0xFFD6EAE2),
    heroContainer = Color(0xFF0B3B2B),
    heroOnContainer = Color(0xFFFFFFFF),
    heroGradientStart = Color(0xFF0B3B2B),
    heroGradientEnd = Color(0xFF256343),
    accentLime = Color(0xFFC5EE4B),
    onAccentLime = Color(0xFF082216),
    mintBackdropTop = Color(0xFFE4F2E6),
    navCapsuleContainer = Color(0xFF0B3828),
    navCapsuleActivePill = Color(0xFFC5EE4B),
    navCapsuleOnActivePill = Color(0xFF082216),
    subtleText = Color(0xFF6B7D75),
)

val DarkSemanticCallColors = SemanticCallColors(
    incoming = Color(0xFF66C6B5),
    outgoing = Color(0xFF78A9FF),
    missed = Color(0xFFFCA5A5),
    rejected = Color(0xFFFCD34D),
    blocked = Color(0xFF8AA8A4),
    highlight = Color(0xFFA9C9FF),
    heroContainer = Color(0xFF102A2C),
    heroOnContainer = Color(0xFFF4F7FC),
    heroGradientStart = Color(0xFF0E262A),
    heroGradientEnd = Color(0xFF193A3C),
    accentLime = Color(0xFF66C6B5),
    onAccentLime = Color(0xFF04221E),
    mintBackdropTop = Color(0xFF081B32),
    navCapsuleContainer = Color(0xFF102A2C),
    navCapsuleActivePill = Color(0xFF78A9FF),
    navCapsuleOnActivePill = Color(0xFF061B38),
    subtleText = Color(0xFF8FB6B0),
)
