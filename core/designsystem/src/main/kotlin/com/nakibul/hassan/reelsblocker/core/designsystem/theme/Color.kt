package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Brand palette: charcoal "ink" surfaces with a warm "ember" orange accent and a soft orange glow
 * on key elements. Orange is far from YouTube red (#FF0000), so nothing resembles YouTube branding
 * (PLAY_COMPLIANCE). Text pairs are checked for WCAG AA (>= 4.5:1) in both themes by ContrastTest.
 */
internal object BrandColors {
    // Ink: neutral charcoal with a hint of warmth, darkest first.
    val Ink950 = Color(0xFF0C0C0E)
    val Ink900 = Color(0xFF151518)
    val Ink850 = Color(0xFF1B1B1F)
    val Ink800 = Color(0xFF222227)
    val Ink700 = Color(0xFF2D2D33)
    val Ink600 = Color(0xFF3A3A41)
    val Ink400 = Color(0xFF6E6862)

    // Secondary text on dark glass: light enough that it stays AA over the glow (ADR-069).
    val Ink200 = Color(0xFFCFC9C3)
    val Ink100 = Color(0xFFF1EEEA)

    // Paper: warm off-whites for the light theme.
    val Paper50 = Color(0xFFFBF8F5)
    val Paper100 = Color(0xFFF4EFEA)
    val Paper150 = Color(0xFFECE5DE)
    val Paper200 = Color(0xFFE2D9D0)
    val Paper600 = Color(0xFF5C544D)
    val Paper900 = Color(0xFF1D1815)

    // Ember: the orange accent.
    val Ember100 = Color(0xFFFFE3CC)
    val Ember200 = Color(0xFFFFD0A8)
    val Ember400 = Color(0xFFFF8A1F)
    val Ember300 = Color(0xFFFFB066)
    val Ember700 = Color(0xFFB04A00)
    val Ember900 = Color(0xFF4A2200)
    val Ember950 = Color(0xFF1F0F00)

    val White = Color(0xFFFFFFFF)
}

/** Semantic status colors used by counters, chips and the Blocked screen. */
@Immutable
data class SemanticColors(
    val success: Color,
    val onSuccessContainer: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarningContainer: Color,
    val warningContainer: Color,
    val danger: Color,
    val onDangerContainer: Color,
    val dangerContainer: Color,
    val accentGradientStart: Color,
    val accentGradientEnd: Color
)

internal val DarkSemanticColors =
    SemanticColors(
        success = Color(0xFF4ADE9B),
        onSuccessContainer = Color(0xFFC6F7DD),
        successContainer = Color(0xFF0E3324),
        // Yellow, not orange, so a warning never looks like the brand accent.
        warning = Color(0xFFFFD84D),
        onWarningContainer = Color(0xFFFFF0B8),
        warningContainer = Color(0xFF3D3206),
        danger = Color(0xFFFF7A7A),
        onDangerContainer = Color(0xFFFFDAD6),
        dangerContainer = Color(0xFF4F1414),
        accentGradientStart = BrandColors.Ember400,
        accentGradientEnd = BrandColors.Ember300
    )

internal val LightSemanticColors =
    SemanticColors(
        success = Color(0xFF0A7A4B),
        onSuccessContainer = Color(0xFF053520),
        successContainer = Color(0xFFCFF5E1),
        // Golden amber rather than olive (0x7A5C00 read as muddy); still AA on the paper background.
        warning = Color(0xFF8F6500),
        onWarningContainer = Color(0xFF332600),
        warningContainer = Color(0xFFFFF0B8),
        danger = Color(0xFFB3261E),
        onDangerContainer = Color(0xFF410E0B),
        dangerContainer = Color(0xFFFFDAD6),
        accentGradientStart = BrandColors.Ember700,
        accentGradientEnd = BrandColors.Ember400
    )
