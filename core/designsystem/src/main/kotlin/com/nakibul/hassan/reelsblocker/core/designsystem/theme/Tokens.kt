package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4 dp spacing grid. Use these instead of literal dp values in layouts. */
@Immutable
data class Spacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    /** Minimum touch target (F15). */
    val minTouchTarget: Dp = 48.dp
)

/** Elevation tokens; the brand look relies on soft tonal elevation rather than heavy shadows. */
@Immutable
data class Elevation(val level0: Dp = 0.dp, val level1: Dp = 1.dp, val level2: Dp = 3.dp, val level3: Dp = 6.dp)

internal val ReelsShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )

/**
 * Motion tokens (brief §6.1/6.2). Durations in ms; easing follows Material emphasized curves.
 * When reduce-motion is on, components must swap to [Motion.reduced] (crossfades only).
 */
@Immutable
data class Motion(
    val durationShort: Int = 150,
    val durationMedium: Int = 250,
    val durationLong: Int = 400,
    val durationExtraLong: Int = 600,
    val emphasized: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
    val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f),
    val emphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f),
    val standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
    val reduced: Boolean = false
) {
    /** Bouncy spring for the hero switch and counters. */
    fun <T> bouncy(): SpringSpec<T> = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)

    /** Calm spring for layout and progress changes. */
    fun <T> gentle(): SpringSpec<T> = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessLow)
}
