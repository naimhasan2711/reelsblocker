package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens

/** One line of an [OriginMenu]. */
data class MenuAction(val label: String, @DrawableRes val icon: Int, val onClick: () -> Unit)

/**
 * A menu that grows out of the button that opened it and shrinks back into it (ADR-075). Put it in a
 * box with that button. It opens downwards, or upwards when there is no room below.
 */
@Composable
fun OriginMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: List<MenuAction>
) {
    val open = remember { MutableTransitionState(false) }.apply { targetState = expanded }
    if (!open.currentState && !open.targetState) return
    val origin = remember { mutableStateOf(TransformOrigin(1f, 0f)) }
    val margin = with(LocalDensity.current) { SHADOW_ROOM.dp.roundToPx() }
    val position = remember(margin) { AnchoredPosition(margin) { origin.value = it } }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        val reduced = ReelsTokens.motion.reduced
        val transition = rememberTransition(open, label = "menu")
        val grown by transition.animateFloat(
            { if (targetState && !reduced) spring(GROW_DAMPING, GROW_STIFFNESS) else tween(SHRINK_MILLIS) },
            label = "menuGrow"
        ) { if (it) 1f else 0f }
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(MENU_RADIUS.dp)
        Column(
            modifier =
                Modifier
                    .graphicsLayer {
                        alpha = grown.coerceIn(0f, 1f)
                        val scale = if (reduced) 1f else START_SCALE + (1f - START_SCALE) * grown
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = origin.value
                    }.padding(SHADOW_ROOM.dp)
                    .shadow(ReelsTokens.elevation.level3, shape)
                    .background(colors.surfaceContainerHigh, shape)
                    .border(ReelsSizes.borderThin, colors.onSurface.copy(alpha = EDGE_ALPHA), shape)
                    .clip(shape)
                    .width(IntrinsicSize.Max)
        ) {
            actions.forEach { action ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = ReelsTokens.spacing.minTouchTarget)
                            .clickable(role = Role.Button) {
                                onDismiss()
                                action.onClick()
                            }.padding(horizontal = ReelsTokens.spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
                ) {
                    Icon(
                        painterResource(action.icon),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(ReelsSizes.iconSmall)
                    )
                    Text(action.label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                }
            }
        }
    }
}

/** Lines the menu's end edge up with the anchor's and reports the point it should grow from. */
internal class AnchoredPosition(private val margin: Int, private val onOrigin: (TransformOrigin) -> Unit) :
    PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val wantedX =
            if (layoutDirection == LayoutDirection.Ltr) {
                anchorBounds.right - popupContentSize.width + margin
            } else {
                anchorBounds.left - margin
            }
        val x = wantedX.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.bottom - margin
        val fits = below + popupContentSize.height <= windowSize.height
        val y = if (fits) below else (anchorBounds.top - popupContentSize.height + margin).coerceAtLeast(0)
        val width = popupContentSize.width.coerceAtLeast(1)
        onOrigin(
            TransformOrigin(((anchorBounds.center.x - x).toFloat() / width).coerceIn(0f, 1f), if (fits) 0f else 1f)
        )
        return IntOffset(x, y)
    }
}

private const val MENU_RADIUS = 18
private const val SHADOW_ROOM = 12
private const val START_SCALE = 0.25f
private const val GROW_DAMPING = 0.72f
private const val GROW_STIFFNESS = 420f
private const val SHRINK_MILLIS = 140
private const val EDGE_ALPHA = 0.10f
