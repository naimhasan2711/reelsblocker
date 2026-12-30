// The shared layout building blocks (rows, chips, segmented control, banners) live together on purpose.
@file:Suppress("TooManyFunctions")

package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens

/** Top bar for secondary screens: title plus a back arrow (mirrored in RTL), as a glass pane. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsTopBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit
) {
    TopAppBar(
        modifier = Modifier.glass(0),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(ReelsIcons.ArrowBack), contentDescription = backLabel)
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
    )
}

/** The one primary call to action per screen: full width, 56 dp tall. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .magnetic(enabled)
                .then(if (enabled) Modifier.glow(CircleShape) else Modifier)
                .fillMaxWidth()
                .heightIn(min = PRIMARY_BUTTON_HEIGHT.dp)
                // Orange liquid glass: tinted strongly enough that the label always reads.
                .glass(
                    PRIMARY_BUTTON_HEIGHT / 2,
                    tint = if (enabled) colors.primary.copy(alpha = PRIMARY_GLASS) else null,
                    interactionSource = press
                )
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = press,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = ReelsTokens.spacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = DISABLED_ALPHA)
        )
    }
}

/** Secondary action: clear liquid glass, same size as [PrimaryButton]. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .magnetic()
                .heightIn(min = PRIMARY_BUTTON_HEIGHT.dp)
                .glass(PRIMARY_BUTTON_HEIGHT / 2, interactionSource = press)
                .clip(CircleShape)
                .clickable(interactionSource = press, indication = null, role = Role.Button, onClick = onClick)
                .padding(horizontal = ReelsTokens.spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * Glass chip: orange glass with a check when selected, clear glass otherwise. [role] is what TalkBack
 * announces: [Role.Checkbox] for toggles (several can be on), [Role.RadioButton] for one-of choices.
 */
@Composable
fun ReelsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Checkbox
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .heightIn(min = CHIP_HEIGHT.dp)
                .glass(CHIP_HEIGHT / 2, tint = if (selected) colors.primary.copy(alpha = SELECTED_CHIP_GLASS) else null)
                .clip(CircleShape)
                .selectable(selected = selected, role = role, onClick = onClick)
                .padding(horizontal = ReelsTokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        // Centered, so a chip stretched to a grid cell keeps its label in the middle.
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs, Alignment.CenterHorizontally)
    ) {
        if (selected) {
            Icon(
                painterResource(ReelsIcons.Check),
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(ReelsSizes.iconSmall)
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onPrimary else colors.onSurface
        )
    }
}

/**
 * Choice chips in an even grid: [columns] per row, equal widths, the same gap across and down. Use it
 * instead of a wrapping row, which leaves rows ragged and touching.
 */
@Composable
fun <T> ReelsChipGrid(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = CHIP_GRID_COLUMNS
) {
    Column(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        options.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
                row.forEach { option ->
                    ReelsChip(
                        label = label(option),
                        selected = selected == option,
                        onClick = { onSelect(option) },
                        modifier = Modifier.weight(1f),
                        // One of several: TalkBack says "radio button, 2 of 6", not "checkbox".
                        role = Role.RadioButton
                    )
                }
                // A short last row keeps the same cell width.
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Glass segmented control: one capsule, with an orange glass pill that glides to the selected option. */
@Composable
fun ReelsSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = SEGMENT_HEIGHT.dp)
            .glass(SEGMENT_HEIGHT / 2)
            .padding(SEGMENT_INSET.dp)
    ) {
        GlidingPill(selected, options.size) {
            Box(
                Modifier
                    .fillMaxSize()
                    .glass(SEGMENT_HEIGHT / 2, tint = colors.primary.copy(alpha = SELECTED_CHIP_GLASS))
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selected
                val textColor by animateColorAsState(
                    if (isSelected) colors.onPrimary else colors.onSurface,
                    label = "segmentText"
                )
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = (SEGMENT_HEIGHT - 2 * SEGMENT_INSET).dp)
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                interactionSource = null,
                                // The gliding pill is the feedback; a ripple under it would only smear it.
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) }
                            ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.labelLarge,
                        color = textColor
                    )
                }
            }
        }
    }
}

/** Static row in a settings card: icon, title and value text, nothing to tap. */
@Composable
fun InfoRow(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null
) {
    RowFrame(modifier, icon, title, subtitle) {}
}

/** Navigation row in a settings card: icon, title, optional value text and a chevron. */
@Composable
fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null
) {
    RowFrame(modifier.clickable(onClick = onClick), icon, title, subtitle) {
        Icon(
            painterResource(ReelsIcons.ChevronRight),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * On/off row. Only the switch takes taps; the row groups its text with the switch so screen readers
 * announce "title, switch, on" as one item.
 */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null
) {
    RowFrame(
        modifier.switchRowSemantics(checked, enabled, onCheckedChange),
        icon,
        title,
        subtitle,
        leading
    ) {
        ReelsSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun RowFrame(
    modifier: Modifier,
    @DrawableRes icon: Int?,
    title: String,
    subtitle: String?,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ReelsTokens.spacing.minTouchTarget + ReelsTokens.spacing.sm)
                .padding(vertical = ReelsTokens.spacing.sm, horizontal = ReelsTokens.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        if (leading != null) {
            leading()
        } else if (icon != null) {
            IconBadge(
                icon = icon,
                container = colors.onSurface.copy(alpha = GLASS_FILL_ALPHA),
                content = colors.onSurfaceVariant
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (subtitle !=
                null
            ) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        trailing()
    }
}

/**
 * Text that rolls to its new value (counters, timers): up when [rising], down otherwise. With
 * reduce-motion on it simply changes.
 */
@Composable
fun RollingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    rising: Boolean = true
) {
    val motion = ReelsTokens.motion
    if (motion.reduced) {
        Text(text, style = style, modifier = modifier)
        return
    }
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            val direction = if (rising) 1 else -1
            (
                slideInVertically(
                    tween(motion.durationMedium, easing = motion.emphasizedDecelerate)
                ) { it * direction } +
                    fadeIn()
                )
                .togetherWith(slideOutVertically(tween(motion.durationShort)) { -it * direction } + fadeOut())
        },
        modifier = modifier,
        label = "rolling"
    ) { value -> Text(value, style = style) }
}

/**
 * A slow "breathing" scale for the active-protection hero (signature motion). Static when
 * [active] is false or reduce-motion is on, so nothing moves without meaning.
 */
@Composable
fun Modifier.breathing(active: Boolean): Modifier {
    val motion = ReelsTokens.motion
    if (!active || motion.reduced) return this
    val transition = rememberInfiniteTransition(label = "breathing")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = BREATH_SCALE,
        animationSpec = infiniteRepeatable(tween(BREATH_MS, easing = motion.standard), RepeatMode.Reverse),
        label = "breathScale"
    )
    return this.scale(scale)
}

/** Large icon in a tinted circle for empty states and onboarding pages. */
@Composable
fun HeroIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    IconBadge(
        icon = icon,
        container = colors.primary.copy(alpha = GLASS_ACCENT_ALPHA),
        content = colors.primary,
        size = ReelsSizes.heroRing / 2,
        modifier = modifier
    )
}

private const val PRIMARY_BUTTON_HEIGHT = 56
private const val PRIMARY_GLASS = 0.88f
private const val DISABLED_ALPHA = 0.38f

// 48 dp: the minimum touch target (was 40, too small for TalkBack and motor accessibility).
private const val CHIP_HEIGHT = 48
private const val CHIP_GRID_COLUMNS = 3
private const val SELECTED_CHIP_GLASS = 0.85f
private const val SEGMENT_HEIGHT = 48
private const val SEGMENT_INSET = 4
private const val BREATH_SCALE = 1.035f
private const val BREATH_MS = 2_400
