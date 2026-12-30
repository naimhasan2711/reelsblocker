package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class AnchoredPositionTest {
    private var origin: TransformOrigin? = null
    private val position = AnchoredPosition(margin = 0) { origin = it }
    private val window = IntSize(1000, 2000)
    private val menu = IntSize(400, 300)

    private fun place(
        anchor: IntRect,
        direction: LayoutDirection = LayoutDirection.Ltr
    ) = position.calculatePosition(anchor, window, direction, menu)

    @Test
    fun opensBelowAndGrowsFromTheButton() {
        assertEquals(IntOffset(500, 200), place(IntRect(800, 100, 900, 200)))
        assertEquals(TransformOrigin(0.875f, 0f), origin)
    }

    @Test
    fun opensAboveWhenThereIsNoRoomBelow() {
        assertEquals(IntOffset(500, 1500), place(IntRect(800, 1800, 900, 1900)))
        assertEquals(TransformOrigin(0.875f, 1f), origin)
    }

    @Test
    fun startsAtTheOtherSideInRightToLeft() {
        assertEquals(IntOffset(100, 200), place(IntRect(100, 100, 200, 200), LayoutDirection.Rtl))
        assertEquals(TransformOrigin(0.125f, 0f), origin)
    }
}
