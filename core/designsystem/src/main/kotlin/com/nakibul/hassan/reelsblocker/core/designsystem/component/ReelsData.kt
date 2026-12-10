package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nakibul.hassan.reelsblocker.core.designsystem.R
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.tabularFigures

/** A headline number with its label: the right form for a single total (not a chart). */
@Composable
fun StatTile(
    value: String,
    label: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    /** Optional breakdown under the label, e.g. the per-app split. */
    detail: String? = null
) {
    val colors = MaterialTheme.colorScheme
    ReelsCard(modifier = modifier) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(ReelsSizes.icon)
        )
        Spacer(Modifier.height(ReelsTokens.spacing.sm))
        // Shrinks to fit rather than cutting the unit off ("1 h 23 min" at 200 % font).
        BasicText(
            text = value,
            style = MaterialTheme.typography.headlineMedium.tabularFigures().copy(color = colors.onSurface),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = MIN_VALUE_SP.sp,
                maxFontSize = MaterialTheme.typography.headlineMedium.fontSize
            )
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** One bar of a [BarChart]. [label] is the short axis label, [description] the spoken one. */
data class BarDatum(val value: Float, val label: String, val valueText: String, val description: String)

/**
 * Single-series bar chart (dataviz method): one hue (primary), thin bars with 4 dp rounded tops
 * anchored to the baseline, 2 dp gaps, a recessive baseline and no legend (the card title names
 * the series). Tapping a bar selects it and shows its value above the chart; the selection and the
 * full list of values are exposed to accessibility services, which stands in for a table view.
 */
@Composable
fun BarChart(
    bars: List<BarDatum>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    summary: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val motion = ReelsTokens.motion
    val growth = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(bars.map { it.value }) {
        if (!motion.reduced) {
            growth.snapTo(0f)
            growth.animateTo(1f, motion.gentle())
        }
    }
    val max = bars.maxOfOrNull { it.value }?.takeIf { it > 0f } ?: 1f
    // Right-to-left: the oldest day is on the right, like the label row below (a Row mirrors by
    // itself, a Canvas doesn't). Bar index i is drawn, and tapped, at slot `slotOf(i)`.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slotOf = { index: Int -> if (rtl) bars.lastIndex - index else index }
    val spoken =
        stringResource(R.string.core_designsystem_chart_description, summary, formatList(bars.map { it.description }))
    val focus = selected?.let(bars::getOrNull)
    Column(
        modifier = modifier.semantics {
            contentDescription = spoken
        },
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        Text(
            // The full date: 30-day bars mostly have no axis label of their own.
            text = focus?.description ?: summary,
            style = MaterialTheme.typography.labelLarge.tabularFigures(),
            color = colors.onSurfaceVariant
        )
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Full width, height from the aspect ratio but never taller than CHART_MAX_HEIGHT.
                    .layout { measurable, constraints ->
                        val height =
                            minOf((constraints.maxWidth / CHART_ASPECT).toInt(), CHART_MAX_HEIGHT.dp.roundToPx())
                        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                        layout(placeable.width, height) { placeable.place(0, 0) }
                    }.pointerInput(bars.size, rtl) {
                        detectTapGestures { offset ->
                            if (bars.isNotEmpty()) {
                                val slot = (offset.x / (size.width / bars.size)).toInt().coerceIn(0, bars.lastIndex)
                                onSelect(slotOf(slot))
                            }
                        }
                    }
        ) {
            val slot = size.width / bars.size.coerceAtLeast(1)
            val gap = BAR_GAP.dp.toPx()
            val barWidth = (slot - gap).coerceAtMost(MAX_BAR.dp.toPx())
            val radius = BAR_RADIUS.dp.toPx()
            bars.forEachIndexed { index, bar ->
                val height = size.height * (bar.value / max) * growth.value
                val left = slotOf(index) * slot + (slot - barWidth) / 2
                val tint = if (selected == null ||
                    selected == index
                ) {
                    colors.primary
                } else {
                    colors.primary.copy(alpha = DIMMED)
                }
                if (height > 0f) roundedTopBar(left, barWidth, height.coerceAtLeast(radius), radius, tint)
            }
            drawLine(
                colors.outlineVariant,
                Offset(0f, size.height),
                Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx()
            )
        }
        Row(Modifier.fillMaxWidth()) {
            bars.forEachIndexed { index, bar ->
                Text(
                    text = bar.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected == index) colors.onSurface else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    // A 30-day slot is narrower than "28": let the label spill over its empty neighbours.
                    modifier = Modifier.weight(1f).clickable { onSelect(index) }.wrapContentWidth(unbounded = true)
                )
            }
        }
    }
}

private fun DrawScope.roundedTopBar(
    left: Float,
    width: Float,
    height: Float,
    radius: Float,
    color: Color
) {
    val top = size.height - height
    val path =
        Path().apply {
            addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = left + width,
                    bottom = size.height,
                    topLeftCornerRadius = CornerRadius(radius),
                    topRightCornerRadius = CornerRadius(radius),
                    bottomLeftCornerRadius = CornerRadius.Zero,
                    bottomRightCornerRadius = CornerRadius.Zero
                )
            )
        }
    drawPath(path, color)
}

/**
 * Dots showing how many PIN digits were typed; all dots turn the error color after a wrong PIN.
 * [description] is what TalkBack reads, e.g. "3 digits entered": it changes as digits are typed and
 * is announced politely.
 */
@Composable
fun PinDots(
    entered: Int,
    error: Boolean,
    modifier: Modifier = Modifier,
    slots: Int = PIN_DOT_SLOTS,
    description: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val semantics =
        if (description == null) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            }
        }
    Row(modifier.then(semantics), horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
        repeat(maxOf(slots, entered)) { index ->
            val filled = index < entered
            Canvas(Modifier.size(PIN_DOT.dp)) {
                val radius = size.minDimension / 2
                when {
                    error -> drawCircle(colors.error, radius)
                    filled -> drawCircle(colors.primary, radius)
                    else -> drawCircle(colors.outline, radius, style = Stroke(PIN_DOT_RING.dp.toPx()))
                }
            }
        }
    }
}

/**
 * Numeric keypad: 1–9, then backspace, 0, confirm. Large round keys (≥ 64 dp) for one-handed use.
 * Digits are announced; backspace and confirm carry labels from the caller.
 */
@Composable
fun PinPad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    backspaceLabel: String,
    confirmLabel: String,
    confirmEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", BACK, "0", OK)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
        keys.chunked(PAD_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.lg)) {
                row.forEach { key ->
                    PadKey(key, onDigit, onBackspace, onConfirm, backspaceLabel, confirmLabel, confirmEnabled)
                }
            }
        }
    }
}

@Composable
private fun PadKey(
    key: String,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    backspaceLabel: String,
    confirmLabel: String,
    confirmEnabled: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val enabled = key != OK || confirmEnabled
    // Glass keys; the confirm key turns orange glass once a PIN is long enough.
    val tint = if (key == OK && confirmEnabled) colors.primary.copy(alpha = CONFIRM_GLASS) else null
    Box(
        modifier =
            Modifier
                .size(PAD_KEY.dp)
                .glass(PAD_KEY / 2, tint = tint)
                .clip(CircleShape)
                .clickable(enabled = enabled) {
                    when (key) {
                        BACK -> onBackspace()
                        OK -> onConfirm()
                        else -> onDigit(key.single())
                    }
                },
        contentAlignment = Alignment.Center
    ) {
        when (key) {
            BACK -> Icon(
                painterResource(ReelsIcons.Backspace),
                contentDescription = backspaceLabel,
                tint = colors.onSurface
            )

            OK -> Icon(
                painterResource(ReelsIcons.Check),
                contentDescription = confirmLabel,
                tint = if (confirmEnabled) colors.onPrimary else colors.onSurfaceVariant
            )

            else -> Text(key, style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
        }
    }
}

private const val CHART_ASPECT = 2.2f
private const val CHART_MAX_HEIGHT = 220
private const val MIN_VALUE_SP = 14
private const val BAR_GAP = 2
private const val MAX_BAR = 28
private const val BAR_RADIUS = 4
private const val DIMMED = 0.4f
private const val PIN_DOT = 14
private const val PIN_DOT_RING = 1.5f
private const val PIN_DOT_SLOTS = 4
private const val PAD_KEY = 68
private const val CONFIRM_GLASS = 0.88f
private const val PAD_COLUMNS = 3
private const val BACK = "back"
private const val OK = "ok"

/** "Mon 3, Tue 4 and Wed 5" in the user's language (no hand-joined separators, which don't translate). */
internal fun formatList(items: List<String>): String =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        android.icu.text.ListFormatter.getInstance().format(items)
    } else {
        items.joinToString(", ")
    }
