package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA guard for the brand palette (F15, brief §6.1): text pairs must reach 4.5:1. */
class ContrastTest {
    private fun contrast(
        a: Color,
        b: Color
    ): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun assertAa(
        name: String,
        fg: Color,
        bg: Color
    ) {
        val ratio = contrast(fg, bg)
        assertTrue("$name contrast was $ratio", ratio >= 4.5)
    }

    @Test
    fun darkSchemeTextPairsMeetAa() {
        assertAa("onBackground", DarkColors.onBackground, DarkColors.background)
        assertAa("onSurfaceVariant", DarkColors.onSurfaceVariant, DarkColors.surface)
        assertAa("onPrimary", DarkColors.onPrimary, DarkColors.primary)
        assertAa("onSecondary", DarkColors.onSecondary, DarkColors.secondary)
        assertAa("onPrimaryContainer", DarkColors.onPrimaryContainer, DarkColors.primaryContainer)
        assertAa("onSecondaryContainer", DarkColors.onSecondaryContainer, DarkColors.secondaryContainer)
        assertAa("onSurface on cards", DarkColors.onSurface, DarkColors.surfaceContainerLow)
    }

    @Test
    fun lightSchemeTextPairsMeetAa() {
        assertAa("onBackground", LightColors.onBackground, LightColors.background)
        assertAa("onSurfaceVariant", LightColors.onSurfaceVariant, LightColors.surface)
        assertAa("onPrimary", LightColors.onPrimary, LightColors.primary)
        assertAa("onSecondary", LightColors.onSecondary, LightColors.secondary)
        assertAa("onPrimaryContainer", LightColors.onPrimaryContainer, LightColors.primaryContainer)
        assertAa("onSecondaryContainer", LightColors.onSecondaryContainer, LightColors.secondaryContainer)
        assertAa("onSurfaceVariant on cards", LightColors.onSurfaceVariant, LightColors.surfaceContainerLow)
    }

    @Test
    fun semanticColorsMeetAaOnBackground() {
        listOf(
            "success" to DarkSemanticColors.success,
            "warning" to DarkSemanticColors.warning,
            "danger" to DarkSemanticColors.danger
        ).forEach { (name, color) -> assertAa("dark $name", color, DarkColors.background) }
        listOf(
            "success" to LightSemanticColors.success,
            "warning" to LightSemanticColors.warning,
            "danger" to LightSemanticColors.danger
        ).forEach { (name, color) -> assertAa("light $name", color, LightColors.background) }
        assertAa(
            "dark successContainer",
            DarkSemanticColors.onSuccessContainer,
            DarkSemanticColors.successContainer
        )
        assertAa(
            "light dangerContainer",
            LightSemanticColors.onDangerContainer,
            LightSemanticColors.dangerContainer
        )
    }
}
