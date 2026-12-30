package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.R
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.tabularFigures

/** The app's icon set: one Material Symbols family, always tinted by the caller. */
object ReelsIcons {
    @DrawableRes val Shield = R.drawable.ic_reels_shield

    @DrawableRes val Add = R.drawable.ic_reels_add

    @DrawableRes val Remove = R.drawable.ic_reels_remove

    @DrawableRes val Check = R.drawable.ic_reels_check

    @DrawableRes val CheckCircle = R.drawable.ic_reels_check_circle

    @DrawableRes val Warning = R.drawable.ic_reels_warning

    @DrawableRes val Error = R.drawable.ic_reels_error

    @DrawableRes val Block = R.drawable.ic_reels_block

    @DrawableRes val Timer = R.drawable.ic_reels_timer

    @DrawableRes val Counter = R.drawable.ic_reels_counter

    @DrawableRes val Lock = R.drawable.ic_reels_lock

    @DrawableRes val Schedule = R.drawable.ic_reels_schedule

    @DrawableRes val Paused = R.drawable.ic_reels_pause_circle

    @DrawableRes val Info = R.drawable.ic_reels_info

    @DrawableRes val ArrowBack = R.drawable.ic_reels_arrow_back

    @DrawableRes val ChevronRight = R.drawable.ic_reels_chevron_right

    @DrawableRes val Tune = R.drawable.ic_reels_tune

    @DrawableRes val BarChart = R.drawable.ic_reels_bar_chart

    @DrawableRes val Home = R.drawable.ic_reels_home

    @DrawableRes val Notifications = R.drawable.ic_reels_notifications

    @DrawableRes val Battery = R.drawable.ic_reels_battery

    @DrawableRes val Calendar = R.drawable.ic_reels_calendar

    @DrawableRes val Key = R.drawable.ic_reels_key

    @DrawableRes val Delete = R.drawable.ic_reels_delete

    @DrawableRes val Backspace = R.drawable.ic_reels_backspace

    @DrawableRes val Accessibility = R.drawable.ic_reels_accessibility

    @DrawableRes val Palette = R.drawable.ic_reels_palette

    @DrawableRes val Flame = R.drawable.ic_reels_flame

    @DrawableRes val LockOpen = R.drawable.ic_reels_lock_open

    @DrawableRes val Search = R.drawable.ic_reels_search

    @DrawableRes val More = R.drawable.ic_reels_more

    @DrawableRes val Close = R.drawable.ic_reels_close

    /** Generic video glyph for YouTube Shorts (no brand logos). */
    @DrawableRes val PlayVideo = R.drawable.ic_reels_play_video

    /** Generic camera glyph for Instagram Reels (no brand logos). */
    @DrawableRes val Camera = R.drawable.ic_reels_camera

    /** Generic film glyph for Facebook Reels (no brand logos). */
    @DrawableRes val Movie = R.drawable.ic_reels_movie

    /** Generic music-note glyph for TikTok (no brand logos). */
    @DrawableRes val Music = R.drawable.ic_reels_music
}

/** Fixed component sizes, so every screen uses the same proportions. */
object ReelsSizes {
    val iconSmall: Dp = 18.dp
    val icon: Dp = 24.dp
    val badge: Dp = 40.dp
    val badgeLarge: Dp = 56.dp
    val heroRing: Dp = 176.dp
    val heroRingCompact: Dp = 132.dp
    val readableWidth: Dp = 640.dp

    /** Space the floating dock takes at the bottom of tab screens: 64 dp capsule + 2 × 10 dp margin. */
    val bottomBar: Dp = 84.dp
    val heroRingStroke: Dp = 12.dp
    val borderThin: Dp = 1.dp
    val borderSelected: Dp = 2.dp
}

/**
 * Standard card: one shape, one surface color and a hairline border everywhere. When [selected]
 * is true the border turns primary and the surface takes a primary tint.
 */
@Composable
fun ReelsCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(CARD_RADIUS.dp)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .scrollTilt()
                // Liquid glass over the ember backdrop; selected cards get orange glass and an orange rim.
                .glass(CARD_RADIUS, tint = if (selected) colors.primary.copy(alpha = SELECTED_GLASS) else null)
                .then(if (selected) Modifier.border(ReelsSizes.borderSelected, colors.primary, shape) else Modifier)
                .clip(shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(ReelsTokens.spacing.lg),
        content = content
    )
}

/**
 * Ember glow: a colored shadow in the primary color around [shape] (Android 9+ draws colored
 * shadows; older versions show none). Used on selected cards and the primary button only.
 */
@Composable
fun Modifier.glow(
    shape: Shape,
    color: Color = MaterialTheme.colorScheme.primary
): Modifier = shadow(GLOW_ELEVATION.dp, shape, clip = false, ambientColor = color, spotColor = color)

/** Round icon badge, used for list leading icons and the brand mark. */
@Composable
fun IconBadge(
    @DrawableRes icon: Int,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = ReelsSizes.badge
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(size / 2))
    }
}

/** Section title above a group of cards. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            modifier
                .padding(start = ReelsTokens.spacing.xs, top = ReelsTokens.spacing.sm)
                .semantics { heading() }
    )
}

/**
 * Circular progress with rounded ends and a track; [progress] in 0..1. Content sits in the middle.
 * Animates changes unless reduce-motion is on. While [glowing] (protection running) the halo pulses
 * and a highlight travels round the arc, read only at draw time so the ring never recomposes for it.
 */
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = ReelsSizes.heroRing,
    stroke: Dp = ReelsSizes.heroRingStroke,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = GLASS_FILL_ALPHA),
    glowing: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val motion = ReelsTokens.motion
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (motion.reduced) snap() else motion.gentle(),
        label = "progress"
    )
    val live = glowing && !motion.reduced
    val glow = rememberInfiniteTransition(label = "glow")
    val pulse =
        glow.animateFloat(
            initialValue = 0f,
            targetValue = if (live) 1f else 0f,
            animationSpec = infiniteRepeatable(tween(GLOW_PULSE_MS, easing = motion.standard), RepeatMode.Reverse),
            label = "glowPulse"
        )
    val spin =
        glow.animateFloat(
            initialValue = 0f,
            targetValue = if (live) FULL_CIRCLE else 0f,
            animationSpec = infiniteRepeatable(tween(GLOW_SPIN_MS, easing = LinearEasing)),
            label = "glowSpin"
        )
    val highlight = lerp(color, Color.White, HIGHLIGHT_MIX)
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val inset = width / 2
            val arcSize = Size(this.size.width - width, this.size.height - width)
            drawArc(trackColor, 0f, FULL_CIRCLE, false, Offset(inset, inset), arcSize, style = Stroke(width))
            if (animated > 0f) {
                val beat = if (live) pulse.value else 0f
                if (live) {
                    // A wide outer halo that swells and fades: the ring "breathes light". Stacked
                    // strokes, widest faintest, fade it out softly instead of ending in a hard edge.
                    val reach = width * (OUTER_GLOW_WIDTH + PULSE_WIDTH * beat)
                    HALO_LAYERS.forEach { layer ->
                        drawArc(
                            color = color.copy(alpha = OUTER_GLOW_ALPHA * (0.4f + beat)),
                            startAngle = START_ANGLE,
                            sweepAngle = FULL_CIRCLE * animated,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(reach * layer, cap = StrokeCap.Round)
                        )
                    }
                }
                // Soft halo under the arc: the signature ember glow.
                drawArc(
                    color = color.copy(alpha = GLOW_ALPHA + PULSE_ALPHA * beat),
                    startAngle = START_ANGLE,
                    sweepAngle = FULL_CIRCLE * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width * GLOW_WIDTH, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color,
                    startAngle = START_ANGLE,
                    sweepAngle = FULL_CIRCLE * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width, cap = StrokeCap.Round)
                )
                if (live) {
                    // A bright spot travelling round the arc: the gradient turns, the arc stays put.
                    val turn = spin.value
                    rotate(turn) {
                        drawArc(
                            brush =
                                Brush.sweepGradient(
                                    0f to Color.Transparent,
                                    SHINE_HEAD to highlight,
                                    SHINE_TAIL to Color.Transparent,
                                    1f to Color.Transparent
                                ),
                            startAngle = START_ANGLE - turn,
                            sweepAngle = FULL_CIRCLE * animated,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
        content()
    }
}

/** Tone of a [StatusBanner] or status pill. */
enum class StatusTone { Success, Warning, Danger }

private data class ToneColors(val container: Color, val content: Color, val accent: Color, @DrawableRes val icon: Int)

@Composable
private fun toneColors(tone: StatusTone): ToneColors {
    val semantic = ReelsTokens.semanticColors
    return when (tone) {
        StatusTone.Success ->
            ToneColors(semantic.successContainer, semantic.onSuccessContainer, semantic.success, ReelsIcons.CheckCircle)

        StatusTone.Warning ->
            ToneColors(semantic.warningContainer, semantic.onWarningContainer, semantic.warning, ReelsIcons.Warning)

        StatusTone.Danger ->
            ToneColors(semantic.dangerContainer, semantic.onDangerContainer, semantic.danger, ReelsIcons.Error)
    }
}

/** Full-width message with an icon and an optional action, e.g. "Protection is off · Fix". */
@Composable
fun StatusBanner(
    title: String,
    body: String?,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val colors = toneColors(tone)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .glass(CARD_RADIUS, tint = colors.container.copy(alpha = BANNER_GLASS))
                .padding(ReelsTokens.spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        Icon(
            painterResource(colors.icon),
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(ReelsSizes.icon)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.content)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.content)
            if (action != null) action()
        }
    }
}

/** Small rounded label with a leading icon, e.g. "Protection is running". */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier
) {
    val colors = toneColors(tone)
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(colors.container)
                .padding(
                    horizontal = ReelsTokens.spacing.md,
                    vertical =
                        ReelsTokens.spacing.xs + ReelsTokens.spacing.xxs
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs + ReelsTokens.spacing.xxs)
    ) {
        Icon(
            painterResource(colors.icon),
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(ReelsSizes.iconSmall)
        )
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.content)
    }
}

/** − value + control with tonal icon buttons and a large tabular value in the middle. */
@Composable
fun ValueStepper(
    value: String,
    decreaseLabel: String,
    increaseLabel: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        StepButton(ReelsIcons.Remove, decreaseLabel, onDecrease)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabularFigures(),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        StepButton(ReelsIcons.Add, increaseLabel, onIncrease)
    }
}

@Composable
private fun StepButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit
) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier
                .size(ReelsTokens.spacing.minTouchTarget)
                .glass(CIRCLE_RADIUS, interactionSource = press)
                .clip(CircleShape)
                .clickable(
                    interactionSource = press,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = label,
                    onClick = onClick
                ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ReelsSizes.icon)
        )
    }
}

private const val SELECTED_GLASS = 0.2f
private const val BANNER_GLASS = 0.55f
private const val CARD_RADIUS = 24
private const val CIRCLE_RADIUS = 24
private const val GLOW_ALPHA = 0.18f
private const val GLOW_WIDTH = 2.2f
private const val PULSE_ALPHA = 0.16f
private const val OUTER_GLOW_ALPHA = 0.045f
private val HALO_LAYERS = listOf(1f, 0.8f, 0.6f, 0.4f)
private const val OUTER_GLOW_WIDTH = 3.4f
private const val PULSE_WIDTH = 1.6f
private const val GLOW_PULSE_MS = 1_800
private const val GLOW_SPIN_MS = 3_600
private const val HIGHLIGHT_MIX = 0.55f
private const val SHINE_HEAD = 0.07f
private const val SHINE_TAIL = 0.14f
private const val GLOW_ELEVATION = 14
private const val FULL_CIRCLE = 360f
private const val START_ANGLE = -90f
