package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material window width classes (compact < 600 dp ≤ medium < 840 dp ≤ expanded). */
enum class WidthClass { Compact, Medium, Expanded }

/**
 * The window the app is laid out in, provided once by the app shell. [shortHeight] is a phone in
 * landscape (height < 480 dp), where hero visuals shrink so content stays reachable.
 */
@Immutable
data class ReelsWindow(val width: WidthClass = WidthClass.Compact, val shortHeight: Boolean = false) {
    val useRail: Boolean get() = width != WidthClass.Compact || shortHeight
    val twoPane: Boolean get() = width == WidthClass.Expanded

    companion object {
        fun of(
            width: Dp,
            height: Dp
        ) = ReelsWindow(
            width =
                when {
                    width >= EXPANDED.dp -> WidthClass.Expanded
                    width >= MEDIUM.dp -> WidthClass.Medium
                    else -> WidthClass.Compact
                },
            shortHeight = height < SHORT_HEIGHT.dp
        )

        private const val MEDIUM = 600
        private const val EXPANDED = 840
        private const val SHORT_HEIGHT = 480
    }
}

val LocalReelsWindow = staticCompositionLocalOf { ReelsWindow() }

/** Space the floating glass navigation bar covers at the bottom of tab screens (0 with a rail). */
val LocalBottomBarInset = staticCompositionLocalOf { 0.dp }

/**
 * Snackbars lifted above the floating dock by [LocalBottomBarInset]: a plain SnackbarHost sits at the
 * bottom of the screen, where the glass dock covers it (found on device, ADR-070).
 */
@Composable
fun ReelsSnackbarHost(state: SnackbarHostState) {
    SnackbarHost(state, Modifier.padding(bottom = LocalBottomBarInset.current))
}

/** Caps a single-column screen at a comfortable reading width and centers it on large windows. */
fun Modifier.readableWidth(): Modifier =
    fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = ReelsSizes.readableWidth)
        .fillMaxWidth()
