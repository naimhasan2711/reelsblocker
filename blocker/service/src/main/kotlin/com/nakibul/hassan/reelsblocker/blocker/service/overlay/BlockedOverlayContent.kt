package com.nakibul.hassan.reelsblocker.blocker.service.overlay

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.nakibul.hassan.reelsblocker.blocker.service.R
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressRing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.formatCountdown
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.tabularFigures
import java.time.Duration
import kotlinx.coroutines.delay

/**
 * Blocked screen UI (brief §6.3). Reads [lockInfo] once a second and counts down locally between
 * state updates. Closes when the lock ends, after a short grace period if the lock hasn't been
 * persisted yet (the limit was hit a moment ago). Phase 3 adds the signature animations.
 */
@Composable
fun BlockedOverlayContent(
    lockInfo: () -> LockInfo?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val provider by rememberUpdatedState(lockInfo)
    val shownAt = remember { SystemClock.elapsedRealtime() }
    var snapshot by remember { mutableStateOf(lockInfo()) }
    var snapshotAt by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    var left by remember { mutableStateOf(snapshot?.remaining) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val latest = provider()
            if (latest != snapshot) {
                snapshot = latest
                snapshotAt = now
            }
            val current = snapshot
            if (current == null) {
                if (now - shownAt > GRACE_MS) onClose()
            } else {
                val next = current.remaining.minusMillis(now - snapshotAt)
                left = if (next.isNegative) Duration.ZERO else next
                if (left?.isZero == true) onClose()
            }
            delay(TICK_MS)
        }
    }
    BlockedOverlayLayout(snapshot = snapshot, left = left, onClose = onClose, modifier = modifier)
}

@Composable
private fun BlockedOverlayLayout(
    snapshot: LockInfo?,
    left: Duration?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val spacing = ReelsTokens.spacing
    val backdrop = Brush.verticalGradient(
        listOf(colors.primaryContainer.copy(alpha = BACKDROP_TINT), colors.background)
    )
    Box(modifier = modifier.fillMaxSize().background(colors.background).background(backdrop)) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(
                horizontal = spacing.xl,
                vertical = spacing.xl
            ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                // Scrolls when a phone is in landscape; never wider than a comfortable reading width.
                modifier = Modifier.weight(1f).readableWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.lg, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProgressRing(progress = 1f, color = colors.primary, size = ReelsSizes.heroRing) {
                    IconBadge(
                        icon = ReelsIcons.Lock,
                        container = colors.primaryContainer,
                        content = colors.onPrimaryContainer,
                        size = ReelsSizes.heroRing / 2
                    )
                }
                Text(
                    text = stringResource(R.string.blocker_blocked_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text =
                        stringResource(
                            if (snapshot?.lockAllYouTube !=
                                false
                            ) {
                                R.string.blocker_blocked_body_all
                            } else {
                                R.string.blocker_blocked_body_shorts
                            }
                        ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                left?.let {
                    ReelsCard {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.blocker_blocked_unlocks_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant
                            )
                            Text(
                                text = formatCountdown(it),
                                style = MaterialTheme.typography.displaySmall.tabularFigures(),
                                color = colors.onSurface
                            )
                        }
                    }
                }
            }
            Button(
                onClick = onClose,
                modifier = Modifier.readableWidth().heightIn(min = spacing.minTouchTarget)
            ) {
                Text(stringResource(R.string.blocker_blocked_close))
            }
        }
    }
}

private const val BACKDROP_TINT = 0.45f
private const val TICK_MS = 1_000L
private const val GRACE_MS = 3_000L

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Preview(name = "Font 2x", fontScale = 2f)
@Preview(name = "RTL", locale = "ar")
@Composable
private fun BlockedOverlayPreview() {
    ReelsTheme { BlockedOverlayContent(lockInfo = { LockInfo(Duration.ofMinutes(83), true) }, onClose = {}) }
}
