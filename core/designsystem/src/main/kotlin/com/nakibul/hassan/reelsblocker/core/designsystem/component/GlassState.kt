package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.LocalReduceTransparency
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Frosted glass for surfaces that float over scrolling content: the navigation bar and top bars
 * (ADR-042). Cards and text panels stay solid so text contrast never depends on what scrolls behind.
 *
 * Android 12+ blurs live with RenderEffect; older versions and "reduce transparency" get a nearly
 * opaque tint, so bar labels always meet contrast. Screens never use Haze directly.
 */
@Stable
class GlassState internal constructor(internal val haze: HazeState)

@Composable
fun rememberGlassState(): GlassState = GlassState(rememberHazeState())

/** Marks the content that glass surfaces above it blur. */
fun Modifier.glassSource(state: GlassState): Modifier = hazeSource(state.haze)

/** Paints this surface as frosted glass over [state]'s content. Give the surface a transparent container. */
@Composable
fun Modifier.glassSurface(state: GlassState): Modifier {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val backdrop = MaterialTheme.colorScheme.background
    if (LocalReduceTransparency.current) return background(surface)
    val style =
        remember(surface, backdrop) {
            HazeBlurStyle {
                blurRadius(GLASS_BLUR.dp)
                noiseFactor(GLASS_NOISE)
                backgroundColor(backdrop)
                colorEffects(listOf(HazeColorEffect.tint(surface.copy(alpha = GLASS_TINT))))
                fallbackColorEffect(HazeColorEffect.tint(surface.copy(alpha = FALLBACK_TINT)))
            }
        }
    return hazeBlur(HazeInput.Sources(state.haze), style)
}

private const val GLASS_BLUR = 24
private const val GLASS_NOISE = 0.04f
private const val GLASS_TINT = 0.72f
private const val FALLBACK_TINT = 0.95f
