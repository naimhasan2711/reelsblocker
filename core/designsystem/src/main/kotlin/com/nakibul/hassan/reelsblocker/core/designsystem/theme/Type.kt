package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type scale. Phase 3 swaps [BrandFontFamily] for a bundled Plus Jakarta Sans (docs/BACKLOG.md);
 * the scale itself is final. Sizes are in sp so they follow system font scaling up to 200 %.
 */
internal val BrandFontFamily: FontFamily = FontFamily.SansSerif

private fun style(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    letterSpacing: Double = 0.0
) = TextStyle(
    fontFamily = BrandFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp
)

internal val ReelsTypography =
    Typography(
        displayLarge = style(57, 64, FontWeight.Bold, -0.25),
        displayMedium = style(45, 52, FontWeight.Bold),
        displaySmall = style(36, 44, FontWeight.SemiBold),
        headlineLarge = style(32, 40, FontWeight.SemiBold),
        headlineMedium = style(28, 36, FontWeight.SemiBold),
        headlineSmall = style(24, 32, FontWeight.SemiBold),
        titleLarge = style(22, 28, FontWeight.SemiBold),
        titleMedium = style(16, 24, FontWeight.SemiBold, 0.15),
        titleSmall = style(14, 20, FontWeight.Medium, 0.1),
        bodyLarge = style(16, 24, FontWeight.Normal, 0.5),
        bodyMedium = style(14, 20, FontWeight.Normal, 0.25),
        bodySmall = style(12, 16, FontWeight.Normal, 0.4),
        labelLarge = style(14, 20, FontWeight.Medium, 0.1),
        labelMedium = style(12, 16, FontWeight.Medium, 0.5),
        labelSmall = style(11, 16, FontWeight.Medium, 0.5)
    )

/** Tabular (fixed-width) figures for every counter and timer so digits don't jitter while animating. */
fun TextStyle.tabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")
