package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nakibul.hassan.reelsblocker.core.designsystem.R

/**
 * Brand type: Plus Jakarta Sans (SIL OFL 1.1, `res/raw/license_plus_jakarta_sans.txt`), bundled as
 * one variable font so every weight comes from a single 176 KB file and no network is used.
 * Sizes are in sp so they follow system font scaling up to 200 %.
 */
private fun jakarta(weight: FontWeight) =
    Font(
        resId = R.font.plus_jakarta_sans,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
    )

internal val BrandFontFamily: FontFamily =
    FontFamily(
        jakarta(FontWeight.Normal),
        jakarta(FontWeight.Medium),
        jakarta(FontWeight.SemiBold),
        jakarta(FontWeight.Bold),
        jakarta(FontWeight.ExtraBold)
    )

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
        displayLarge = style(57, 64, FontWeight.ExtraBold, -0.5),
        displayMedium = style(45, 52, FontWeight.Bold, -0.25),
        displaySmall = style(36, 44, FontWeight.Bold, -0.25),
        headlineLarge = style(32, 40, FontWeight.Bold, -0.25),
        headlineMedium = style(28, 36, FontWeight.Bold),
        headlineSmall = style(24, 32, FontWeight.Bold),
        titleLarge = style(22, 28, FontWeight.Bold),
        titleMedium = style(16, 24, FontWeight.SemiBold, 0.15),
        titleSmall = style(14, 20, FontWeight.Medium, 0.1),
        bodyLarge = style(16, 24, FontWeight.Normal, 0.5),
        bodyMedium = style(14, 20, FontWeight.Normal, 0.25),
        bodySmall = style(12, 16, FontWeight.Normal, 0.4),
        labelLarge = style(14, 20, FontWeight.SemiBold, 0.1),
        labelMedium = style(12, 16, FontWeight.Medium, 0.5),
        labelSmall = style(11, 16, FontWeight.Medium, 0.5)
    )

/** Tabular (fixed-width) figures for every counter and timer so digits don't jitter while animating. */
fun TextStyle.tabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")
