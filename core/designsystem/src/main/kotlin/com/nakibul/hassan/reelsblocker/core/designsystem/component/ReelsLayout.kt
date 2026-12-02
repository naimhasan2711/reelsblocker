package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens

/**
 * Top bar for secondary screens: title plus a back arrow (mirrored in RTL). With [glass], content
 * scrolls under a frosted bar; the screen must put [glassSource] on that content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsTopBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    glass: GlassState? = null
) {
    TopAppBar(
        modifier = if (glass != null) Modifier.glassSurface(glass) else Modifier,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(ReelsIcons.ArrowBack), contentDescription = backLabel)
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = if (glass != null) Color.Transparent else MaterialTheme.colorScheme.background,
                scrolledContainerColor = if (glass != null) Color.Transparent else MaterialTheme.colorScheme.background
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
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = (
            if (enabled) {
                modifier.glow(
                    CircleShape
                )
            } else {
                modifier
            }
            ).fillMaxWidth().heightIn(min = PRIMARY_BUTTON_HEIGHT.dp),
        contentPadding = PaddingValues(horizontal = ReelsTokens.spacing.xl)
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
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

/** On/off row; the whole row toggles and is announced as a switch. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    RowFrame(
        modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        icon,
        title,
        subtitle
    ) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun RowFrame(
    modifier: Modifier,
    @DrawableRes icon: Int?,
    title: String,
    subtitle: String?,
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
        if (icon !=
            null
        ) {
            IconBadge(icon = icon, container = colors.surfaceContainerHigh, content = colors.onSurfaceVariant)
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
        container = colors.primaryContainer,
        content = colors.onPrimaryContainer,
        size = ReelsSizes.heroRing / 2,
        modifier = modifier
    )
}

private const val PRIMARY_BUTTON_HEIGHT = 56
private const val BREATH_SCALE = 1.035f
private const val BREATH_MS = 2_400
