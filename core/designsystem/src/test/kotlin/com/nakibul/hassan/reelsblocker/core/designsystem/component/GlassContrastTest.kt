package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.DarkColors
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Text on liquid glass must stay readable where the backdrop is brightest (ADR-069). Glass shows the
 * backdrop through a white tint, so the worst case is every ember orb at its peak, stacked, under the
 * tint. Blur only averages the backdrop, so it can't make that spot any brighter. Body text needs
 * 4.5:1; the accent (buttons, links) is large or bold and needs 3:1.
 */
class GlassContrastTest {
    private companion object {
        const val GRID = 60
        const val SCREEN_W = 1260f
        const val SCREEN_H = 2800f
        const val WORST = 3
        const val HALF = 0.5f
    }

    private fun contrast(
        a: Color,
        b: Color
    ): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    /**
     * The backdrop behind glass at its brightest, under the tint. The backdrop is drawn exactly as
     * GlassBackdrop draws it (radial gradients fading linearly to transparent) on a tall phone screen,
     * sampled on a grid; the brightest few points are returned.
     */
    private fun worstGlass(
        scheme: ColorScheme,
        orbs: List<Orb>,
        tint: Float
    ): List<Color> {
        val samples =
            (0..GRID).flatMap { gx ->
                (0..GRID).map { gy ->
                    val x = gx.toFloat() / GRID * SCREEN_W
                    val y = gy.toFloat() / GRID * SCREEN_H
                    orbs.fold(scheme.background) { acc, orb ->
                        val dx = x - orb.x * SCREEN_W
                        val dy = y - orb.y * SCREEN_H
                        val fade = 1f - kotlin.math.sqrt(dx * dx + dy * dy) / (orb.radius * SCREEN_H)
                        if (fade <= 0f) acc else orb.color.copy(alpha = orb.color.alpha * fade).compositeOver(acc)
                    }
                }
            }
        // Light text: the brightest backdrop is the worst. Dark text: the darkest.
        val sorted = samples.sortedBy { it.luminance() }
        val worst = if (scheme.onSurface.luminance() > HALF) sorted.takeLast(WORST) else sorted.take(WORST)
        return worst.map { Color.White.copy(alpha = tint).compositeOver(it) }
    }

    private fun problems(
        theme: String,
        scheme: ColorScheme,
        orbs: List<Orb>,
        tint: Float
    ): List<String> =
        worstGlass(scheme, orbs, tint).flatMap { glass ->
            listOf(
                Triple("onSurface", scheme.onSurface, 4.5),
                Triple("onSurfaceVariant", scheme.onSurfaceVariant, 4.5),
                Triple("primary", scheme.primary, 3.0)
            ).mapNotNull { (name, color, needed) ->
                val ratio = contrast(color, glass)
                if (ratio < needed) "$theme $name on glass: ${"%.2f".format(ratio)}:1 (needs $needed)" else null
            }
        }.distinct()

    @Test
    fun textOnGlassIsReadableOverTheBrightestBackdrop() {
        val found =
            problems("dark", DarkColors, DARK_ORBS, DARK_TINT) + problems("light", LightColors, LIGHT_ORBS, LIGHT_TINT)
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun theSwitchOutlineIsVisibleOnBothThemes() {
        // The off switch's edge is drawn in the outline color: a UI boundary needs 3:1 (WCAG 1.4.11).
        listOf(DarkColors, LightColors).forEach { scheme ->
            val ratio = contrast(scheme.outline, scheme.background)
            assert(ratio >= 3.0) { "outline contrast $ratio" }
        }
    }
}
