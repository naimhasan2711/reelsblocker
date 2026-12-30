package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Capsule on/off switch in the liquid glass style (ADR-050): a frosted track when off, a glowing
 * accent gradient when on, and a white thumb that glides across. With [onCheckedChange] the switch
 * itself is the touch target (at least 48 dp). It has no semantics of its own: give the row that holds
 * it [switchRowSemantics], so screen readers announce the row's label with the switch state.
 */
@Composable
fun ReelsSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    enabled: Boolean = true
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val pressGrow by animateFloatAsState(if (pressed && enabled) THUMB_PRESS_GROW else 0f, label = "switchPress")
    val colors = MaterialTheme.colorScheme
    val reduced = ReelsTokens.motion.reduced
    val density = LocalDensity.current
    val travelPx = with(density) { (SWITCH_WIDTH - SWITCH_HEIGHT).dp.toPx() }
    val glowPx = with(density) { SWITCH_GLOW.dp.toPx() }
    // One eased progress drives thumb, track, edge and glow together. "Reduce motion" keeps a
    // shorter slide instead of a jump: a 20 dp thumb move is not the kind of motion it is meant to remove.
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec =
            tween(
                durationMillis = if (reduced) SWITCH_REDUCED_MILLIS else SWITCH_MILLIS,
                easing = FastOutSlowInEasing
            ),
        label = "switchProgress"
    )
    // Toggle squash (ADR-075): landing presses the thumb flat against the end, then it springs round.
    val squash = remember { Animatable(0f) }
    var settled by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (settled == checked) return@LaunchedEffect
        settled = checked
        if (reduced) return@LaunchedEffect
        squash.snapTo(0f)
        delay(SQUASH_DELAY_MILLIS)
        squash.animateTo(1f, tween(SQUASH_MILLIS))
        squash.animateTo(0f, spring(SQUASH_DAMPING, SQUASH_STIFFNESS))
    }
    val offTrack = colors.onSurface.copy(alpha = OFF_TRACK_ALPHA)
    // The off track's edge is the outline color at full strength: at 14 % onSurface it was about
    // 1.3:1 on the light theme, too faint to see where the switch is (WCAG 1.4.11 asks for 3:1).
    val edge = colors.outline
    val accent = colors.primary
    val accentLight = lerp(accent, Color.White, ACCENT_LIGHTEN)
    val gradient = Brush.horizontalGradient(listOf(accent, accentLight))
    val track = RoundedCornerShape(50)
    Box(
        modifier =
            modifier
                .then(
                    if (onCheckedChange != null) {
                        // Touch only: the row describes the switch to screen readers (switchRowSemantics).
                        Modifier
                            .clearAndSetSemantics {}
                            .minimumInteractiveComponentSize()
                            .clickable(
                                interactionSource = press,
                                indication = null,
                                enabled = enabled,
                                onClick = { onCheckedChange(!checked) }
                            )
                    } else {
                        Modifier
                    }
                ).alpha(if (enabled) 1f else DISABLED_ALPHA)
                .size(SWITCH_WIDTH.dp, SWITCH_HEIGHT.dp)
                .graphicsLayer {
                    shape = track
                    clip = false
                    shadowElevation = if (enabled) glowPx * progress else 0f
                    ambientShadowColor = accent
                    spotShadowColor = accent
                }.clip(track)
                .drawBehind {
                    drawRect(offTrack)
                    drawRect(gradient, alpha = progress)
                }.border(1.dp, edge.copy(alpha = edge.alpha * (1f - progress)), track)
                .padding(THUMB_INSET.dp)
    ) {
        Box(
            modifier =
                Modifier
                    .size((SWITCH_HEIGHT - 2 * THUMB_INSET).dp)
                    .graphicsLayer {
                        translationX = travelPx * progress
                        // It stretches along the way and thins a little, as if it kept its volume. Pressing
                        // widens it too. Both grow from the end it leans on, so it stays inside the track.
                        val stretch = if (reduced) 0f else sin(PI.toFloat() * progress)
                        scaleX = 1f + THUMB_STRETCH * stretch + pressGrow - THUMB_SQUASH * squash.value
                        scaleY = 1f - THUMB_THIN * stretch + THUMB_BULGE * squash.value
                        transformOrigin = TransformOrigin(progress, 0.5f)
                        shadowElevation = THUMB_ELEVATION.dp.toPx()
                        shape = CircleShape
                    }.background(Color.White, CircleShape)
        )
    }
}

/**
 * Makes a row read as one switch to screen readers ("label, switch, on"; double-tap toggles) while
 * finger taps go only to the [ReelsSwitch] inside it.
 */
fun Modifier.switchRowSemantics(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
): Modifier =
    semantics(mergeDescendants = true) {
        role = Role.Switch
        toggleableState = ToggleableState(checked)
        if (!enabled) disabled()
        onClick {
            if (enabled) onCheckedChange(!checked)
            enabled
        }
    }

/**
 * Round selection mark for single-choice lists: a thin ring when unselected, a filled accent
 * circle with a check that pops in when selected. Purely visual.
 */
@Composable
fun SelectionMark(
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val reduced = ReelsTokens.motion.reduced
    val fill by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = if (reduced) {
            snap()
        } else {
            spring(
                dampingRatio = CHECK_DAMPING,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "selectionFill"
    )
    Box(
        modifier =
            modifier
                .size(MARK_SIZE.dp)
                .border(
                    width = MARK_RING.dp,
                    color = colors.onSurface.copy(alpha = RING_ALPHA * (1f - fill.coerceIn(0f, 1f))),
                    shape = CircleShape
                ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier =
                Modifier
                    .size(MARK_SIZE.dp)
                    .scale(fill)
                    .background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(ReelsIcons.Check),
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(CHECK_SIZE.dp)
            )
        }
    }
}

/**
 * Single-choice option as its own tile (ADR-050). Selected: accent-tinted glass, an accent outline,
 * a filled icon square and a check mark. Unselected: a faint frosted tile. The whole tile is the
 * touch target and is announced as a radio button.
 */
@Composable
fun ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    @DrawableRes icon: Int? = null
) {
    val colors = MaterialTheme.colorScheme
    val reduced = ReelsTokens.motion.reduced
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val colorSpec = if (reduced) snap<Color>() else tween(ReelsTokens.motion.durationShort)
    val tileColor by animateColorAsState(
        if (selected) {
            colors.primary.copy(
                alpha = SELECTED_TILE_ALPHA
            )
        } else {
            colors.onSurface.copy(alpha = IDLE_TILE_ALPHA)
        },
        colorSpec,
        label = "choiceTile"
    )
    val edgeColor by animateColorAsState(
        if (selected) {
            colors.primary.copy(
                alpha = SELECTED_EDGE_ALPHA
            )
        } else {
            colors.onSurface.copy(alpha = IDLE_EDGE_ALPHA)
        },
        colorSpec,
        label = "choiceEdge"
    )
    val scale by animateFloatAsState(
        if (pressed && !reduced) PRESSED_SCALE else 1f,
        label = "choicePress"
    )
    val shape = RoundedCornerShape(TILE_RADIUS.dp)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .scale(scale)
                .heightIn(min = ReelsTokens.spacing.minTouchTarget)
                .clip(shape)
                .background(tileColor)
                .border(if (selected) SELECTED_EDGE.dp else 1.dp, edgeColor, shape)
                .selectable(
                    selected = selected,
                    interactionSource = press,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = onClick
                ).padding(horizontal = ReelsTokens.spacing.md, vertical = ReelsTokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        if (icon != null) ChoiceIcon(icon, selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        SelectionMark(selected)
    }
}

/** Rounded-square icon: filled accent gradient when selected, frosted when not. */
@Composable
private fun ChoiceIcon(
    @DrawableRes icon: Int,
    selected: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(ICON_RADIUS.dp)
    val accentLight = lerp(colors.primary, Color.White, ACCENT_LIGHTEN)
    Box(
        modifier =
            Modifier
                .size(ICON_TILE.dp)
                .then(if (selected) Modifier.glow(shape, colors.primary.copy(alpha = GLOW_ALPHA)) else Modifier)
                .clip(shape)
                .background(
                    if (selected) {
                        Brush.linearGradient(listOf(accentLight, colors.primary))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                colors.onSurface.copy(alpha = GLASS_FILL_ALPHA),
                                colors.onSurface.copy(alpha = GLASS_FILL_ALPHA)
                            )
                        )
                    }
                ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            modifier = Modifier.size(ICON_GLYPH.dp)
        )
    }
}

private const val SWITCH_WIDTH = 52
private const val SWITCH_HEIGHT = 32
private const val THUMB_INSET = 3
private const val THUMB_ELEVATION = 3
private const val SWITCH_MILLIS = 280
private const val SWITCH_REDUCED_MILLIS = 160
private const val THUMB_STRETCH = 0.36f
private const val THUMB_THIN = 0.14f
private const val THUMB_SQUASH = 0.22f
private const val THUMB_BULGE = 0.10f
private const val SQUASH_DELAY_MILLIS = 190L
private const val SQUASH_MILLIS = 80
private const val SQUASH_DAMPING = 0.38f
private const val SQUASH_STIFFNESS = 420f
private const val THUMB_PRESS_GROW = 0.14f
private const val SWITCH_GLOW = 10
private const val OFF_TRACK_ALPHA = 0.16f
private const val ACCENT_LIGHTEN = 0.22f
private const val GLOW_ALPHA = 0.55f
private const val DISABLED_ALPHA = 0.4f

private const val MARK_SIZE = 24
private const val MARK_RING = 1.6f
private const val RING_ALPHA = 0.38f
private const val CHECK_SIZE = 16
private const val CHECK_DAMPING = 0.5f

private const val TILE_RADIUS = 18
private const val SELECTED_TILE_ALPHA = 0.14f
private const val IDLE_TILE_ALPHA = 0.04f
private const val SELECTED_EDGE_ALPHA = 0.85f
private const val IDLE_EDGE_ALPHA = 0.08f
private const val SELECTED_EDGE = 1.5f
private const val PRESSED_SCALE = 0.98f
private const val ICON_TILE = 44
private const val ICON_RADIUS = 13
private const val ICON_GLYPH = 22
