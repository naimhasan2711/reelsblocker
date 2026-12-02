package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveTest {
    @Test
    fun widthClassesFollowMaterialBreakpoints() {
        assertEquals(WidthClass.Compact, ReelsWindow.of(599.dp, 900.dp).width)
        assertEquals(WidthClass.Medium, ReelsWindow.of(600.dp, 900.dp).width)
        assertEquals(WidthClass.Expanded, ReelsWindow.of(840.dp, 900.dp).width)
    }

    @Test
    fun railOnLargeWindowsAndLandscapePhones() {
        val phone = ReelsWindow.of(393.dp, 851.dp)
        assertFalse(phone.useRail || phone.twoPane || phone.shortHeight)
        val landscape = ReelsWindow.of(851.dp, 393.dp)
        assertTrue(landscape.shortHeight && landscape.useRail)
        val tablet = ReelsWindow.of(1280.dp, 800.dp)
        assertTrue(tablet.useRail && tablet.twoPane)
        assertTrue(ReelsWindow.of(700.dp, 900.dp).useRail)
        assertFalse(ReelsWindow.of(700.dp, 900.dp).twoPane)
    }
}
