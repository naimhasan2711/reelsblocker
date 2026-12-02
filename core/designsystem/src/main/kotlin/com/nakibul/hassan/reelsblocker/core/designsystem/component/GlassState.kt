package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.LocalReduceTransparency
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassAccessibilitySettings
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.LocalGlassAccessibilitySettings
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.SurfaceProfile
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Liquid glass for surfaces that float over scrolling content: the navigation dock and top bars
 * (ADR-047). The content behind is refracted near the edges, with a specular rim and only a light
 * tint, so it reads as glass. Cards and text panels stay solid so body text contrast never depends on
 * what scrolls behind.
 *
 * Full optics need Android 13+ (runtime shaders); older versions get blur and tint, and "Reduce
 * transparency" draws the surface solid. Screens never use Haze directly.
 */
@Stable
class GlassState internal constructor(internal val haze: HazeState)

@Composable
fun rememberGlassState(): GlassState = GlassState(rememberHazeState())

/** Marks the content that glass surfaces above it refract. */
fun Modifier.glassSource(state: GlassState): Modifier = hazeSource(state.haze)

/**
 * Paints this surface as liquid glass over [state]'s content, clipped to [cornerRadius]. Give the
 * surface's own container a transparent color. [interactionSource] lights the glass where it's pressed.
 */
@Composable
fun Modifier.glassSurface(
    state: GlassState,
    cornerRadius: Int = 0,
    interactionSource: MutableInteractionSource? = null
): Modifier {
    val solid = MaterialTheme.colorScheme.surfaceContainerLow
    if (LocalReduceTransparency.current) return background(solid, RoundedCornerShape(cornerRadius.dp))
    val dark = isSystemInDarkTheme()
    val style =
        remember(cornerRadius, dark, solid) {
            GlassStyle {
                shape(RoundedCornerShape(cornerRadius.dp))
                surfaceProfile(SurfaceProfile.Squircle)
                // Light frost in the middle keeps labels legible over busy content; edges still refract.
                optics(GlassOptics.regular.copy(blurRadius = OpticalSizeValue.Fixed(FROST_BLUR.dp)))
                // A whisper of tint: the content behind stays visible, like iOS liquid glass.
                tint(if (dark) Color.White.copy(alpha = DARK_TINT) else Color.White.copy(alpha = LIGHT_TINT))
                backgroundColor(solid.copy(alpha = FALLBACK_ALPHA))
                edgeShadow(Color.Black.copy(alpha = if (dark) DARK_EDGE_SHADOW else LIGHT_EDGE_SHADOW))
                specularIntensity(SPECULAR)
            }
        }
    return hazeGlass(
        input = HazeInput.Sources(state.haze),
        style = style,
        interactionSource =
            interactionSource ?: remember { MutableInteractionSource() }
    )
}

/** Lets the glass library honor the app's own "Reduce transparency" setting. */
@Composable
fun ProvideGlassAccessibility(content: @Composable () -> Unit) {
    val settings =
        GlassAccessibilitySettings(
            reduceTransparency = LocalReduceTransparency.current,
            reducedTransparencyFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    CompositionLocalProvider(LocalGlassAccessibilitySettings provides settings, content = content)
}

private const val DARK_TINT = 0.16f
private const val FROST_BLUR = 18
private const val LIGHT_TINT = 0.45f
private const val FALLBACK_ALPHA = 0.9f
private const val DARK_EDGE_SHADOW = 0.45f
private const val LIGHT_EDGE_SHADOW = 0.18f
private const val SPECULAR = 0.9f
