package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Brand palette: deep indigo/navy base with a violet → teal accent gradient.
 * Deliberately avoids red as a brand color so nothing resembles YouTube branding (PLAY_COMPLIANCE).
 * Pairs used for text were checked for WCAG AA (≥ 4.5:1) in both themes; see docs/DESIGN_QA.md.
 */
internal object BrandColors {
    val Navy950 = Color(0xFF0B0D26)
    val Navy900 = Color(0xFF12153A)
    val Navy800 = Color(0xFF1B1F4D)
    val Navy700 = Color(0xFF282D66)
    val Navy150 = Color(0xFFDADCEE)
    val Navy100 = Color(0xFFE6E7F5)
    val Navy75 = Color(0xFFEEEFF8)
    val Navy50 = Color(0xFFF6F6FC)

    val Violet200 = Color(0xFFC9C1FF)
    val Violet300 = Color(0xFFA99CFA)
    val Violet600 = Color(0xFF5B45D6)
    val Violet800 = Color(0xFF3A2898)

    val Teal200 = Color(0xFF8DF0DD)
    val Teal300 = Color(0xFF5EE0C8)
    val Teal700 = Color(0xFF0D7468)

    val Slate400 = Color(0xFF9AA0C3)
    val Slate600 = Color(0xFF555B80)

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
        successContainer = Color(0xFF0F3D2A),
        warning = Color(0xFFFBC54A),
        onWarningContainer = Color(0xFFFFE9B3),
        warningContainer = Color(0xFF4A3608),
        danger = Color(0xFFFF8F8F),
        onDangerContainer = Color(0xFFFFDAD6),
        dangerContainer = Color(0xFF5C1717),
        accentGradientStart = BrandColors.Violet300,
        accentGradientEnd = BrandColors.Teal300
    )

internal val LightSemanticColors =
    SemanticColors(
        success = Color(0xFF0A7A4B),
        onSuccessContainer = Color(0xFF053520),
        successContainer = Color(0xFFCFF5E1),
        warning = Color(0xFF9A5B00),
        onWarningContainer = Color(0xFF3D2400),
        warningContainer = Color(0xFFFFE6B8),
        danger = Color(0xFFB3261E),
        onDangerContainer = Color(0xFF410E0B),
        dangerContainer = Color(0xFFFFDAD6),
        accentGradientStart = BrandColors.Violet600,
        accentGradientEnd = BrandColors.Teal700
    )
