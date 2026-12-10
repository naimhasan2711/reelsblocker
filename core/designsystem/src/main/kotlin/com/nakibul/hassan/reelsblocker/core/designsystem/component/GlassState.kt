package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.LocalReduceTransparency
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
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
 * Liquid glass (ADR-047, ADR-048). Two layers:
 * - The ember backdrop: soft orange and amber light on charcoal, fixed behind the whole app. Every
 *   card, banner, button, chip and key is glass over it ([Modifier.glass]), so glass has something to
 *   bend; over a flat page it would read as a grey slab.
 * - The navigation dock samples the scrolling content as well ([Modifier.glassSurface]).
 *
 * Full optics need Android 13+ (runtime shaders); older versions get blur and tint; "Reduce
 * transparency" draws every glass element solid. Dialogs open in their own window, which glass can't
 * sample, so core/ui's GlassDialog refracts a copy of the screen instead (ADR-061). Screens never use
 * Haze directly.
 */
@Stable
class GlassState internal constructor(internal val haze: HazeState)

@Composable
fun rememberGlassState(): GlassState = GlassState(rememberHazeState())

/** The backdrop that glass elements refract; null in previews and tests, where glass falls back to solid. */
val LocalBackdropGlass = staticCompositionLocalOf<GlassState?> { null }

/** Marks the content that glass surfaces above it refract. */
fun Modifier.glassSource(state: GlassState): Modifier = hazeSource(state.haze)

/**
 * The fixed ember backdrop with its glass state provided to [content]. Put it at the root of a window
 * (the app frame, the Blocked overlay); screens on top must keep a transparent background.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = rememberGlassState()
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val orbs = if (dark) DARK_ORBS else LIGHT_ORBS
    Box(modifier.fillMaxSize().background(colors.background)) {
        Box(
            Modifier
                .fillMaxSize()
                .glassSource(backdrop)
                .drawBehind {
                    orbs.forEach { orb ->
                        val center = Offset(size.width * orb.x, size.height * orb.y)
                        val radius = size.maxDimension * orb.radius
                        drawCircle(
                            Brush.radialGradient(listOf(orb.color, Color.Transparent), center, radius),
                            radius,
                            center
                        )
                    }
                }
        )
        CompositionLocalProvider(
            LocalBackdropGlass provides backdrop,
            LocalContentColor provides colors.onBackground
        ) { content() }
    }
}

/**
 * Makes this element liquid glass over the ember backdrop, clipped to [cornerRadius]. [tint] colors the
 * glass (orange for primary actions, red or yellow for warnings). Without a backdrop (previews, tests)
 * or with "Reduce transparency", it draws a solid surface instead.
 */
@Composable
fun Modifier.glass(
    cornerRadius: Int,
    tint: Color? = null,
    interactionSource: MutableInteractionSource? = null
): Modifier {
    val backdrop = LocalBackdropGlass.current
    if (backdrop == null || LocalReduceTransparency.current) {
        val surface = MaterialTheme.colorScheme.surfaceContainerLow
        return solidGlass(tint?.compositeOver(surface) ?: surface, cornerRadius, edged = tint == null)
    }
    return glassSurface(backdrop, cornerRadius, tint, interactionSource, frost = ELEMENT_FROST)
}

/**
 * Paints this surface as liquid glass over [state]'s content, clipped to [cornerRadius]. Give the
 * surface's own container a transparent color. [interactionSource] lights the glass where it's pressed.
 */
@Composable
fun Modifier.glassSurface(
    state: GlassState,
    cornerRadius: Int = 0,
    tint: Color? = null,
    interactionSource: MutableInteractionSource? = null,
    frost: Int = DOCK_FROST
): Modifier {
    val solid = MaterialTheme.colorScheme.surfaceContainerLow
    // Android 11 and older can't blur: the glass was a thin tint with text behind it showing through,
    // unreadable in dialogs (found on a Galaxy S9, ADR-071). Draw those surfaces solid instead.
    if (LocalReduceTransparency.current || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
        return solidGlass(tint?.compositeOver(solid) ?: solid, cornerRadius, edged = tint == null)
    }
    val dark = isSystemInDarkTheme()
    val glassTint = tint ?: Color.White.copy(alpha = if (dark) DARK_TINT else LIGHT_TINT)
    val style =
        remember(cornerRadius, dark, solid, glassTint, frost) {
            GlassStyle {
                shape(RoundedCornerShape(cornerRadius.dp))
                surfaceProfile(SurfaceProfile.Squircle)
                // A light frost keeps text on the glass legible; the edges still refract.
                optics(GlassOptics.regular.copy(blurRadius = OpticalSizeValue.Fixed(frost.dp)))
                tint(glassTint)
                backgroundColor(solid.copy(alpha = FALLBACK_ALPHA))
                edgeShadow(Color.Black.copy(alpha = if (dark) DARK_EDGE_SHADOW else LIGHT_EDGE_SHADOW))
                specularIntensity(SPECULAR)
            }
        }
    return hazeGlass(
        input = HazeInput.Sources(state.haze),
        style = style,
        performanceMode = HazePerformanceMode.Balanced,
        interactionSource = interactionSource ?: remember { MutableInteractionSource() }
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

/**
 * Glass drawn solid ("Reduce transparency", Android 11 and older, no backdrop). A hairline edge keeps
 * an element visible on a card of the same color: unselected chips and the − / + buttons vanished on
 * a Galaxy S9 without it (ADR-072).
 */
@Composable
private fun Modifier.solidGlass(
    fill: Color,
    cornerRadius: Int,
    edged: Boolean
): Modifier {
    val shape = RoundedCornerShape(cornerRadius.dp)
    val filled = background(fill, shape)
    // Tinted elements (orange buttons, selected chips) stand out by color. Square surfaces are
    // edge-to-edge bars (top bars): an outline there just boxes the screen edge.
    return if (!edged ||
        cornerRadius == 0
    ) {
        filled
    } else {
        filled.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    }
}

/** A soft light in the backdrop: position and radius as fractions of the window. */
internal data class Orb(val x: Float, val y: Float, val radius: Float, val color: Color)

// 30 % dimmer than first drawn: brighter glows left grey and orange text on glass below WCAG AA
// (GlassContrastTest, ADR-069).
internal val DARK_ORBS =
    listOf(
        Orb(0.15f, 0.12f, 0.55f, Color(0xFFFF8A1F).copy(alpha = 0.24f)),
        Orb(0.95f, 0.45f, 0.5f, Color(0xFFFFB066).copy(alpha = 0.15f)),
        Orb(0.2f, 0.85f, 0.6f, Color(0xFFB04A00).copy(alpha = 0.22f))
    )

internal val LIGHT_ORBS =
    listOf(
        Orb(0.15f, 0.12f, 0.55f, Color(0xFFFFB066).copy(alpha = 0.45f)),
        Orb(0.95f, 0.45f, 0.5f, Color(0xFFFFD0A8).copy(alpha = 0.55f)),
        Orb(0.2f, 0.85f, 0.6f, Color(0xFFFF8A1F).copy(alpha = 0.28f))
    )

internal const val DARK_TINT = 0.16f
internal const val LIGHT_TINT = 0.45f
private const val DOCK_FROST = 18
private const val ELEMENT_FROST = 22
private const val FALLBACK_ALPHA = 0.9f
private const val DARK_EDGE_SHADOW = 0.45f
private const val LIGHT_EDGE_SHADOW = 0.18f
private const val SPECULAR = 0.9f

/** Fill for small shapes sitting on glass (icon circles, ring tracks): translucent, never solid. */
const val GLASS_FILL_ALPHA = 0.1f

/** Orange accent circle on glass (icon badges): tinted, never a solid dark fill. */
const val GLASS_ACCENT_ALPHA = 0.18f
