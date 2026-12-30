package com.nakibul.hassan.reelsblocker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.BarChart
import com.nakibul.hassan.reelsblocker.core.designsystem.component.BarDatum
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GLASS_FILL_ALPHA
import com.nakibul.hassan.reelsblocker.core.designsystem.component.HeroIcon
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LiquidHeart
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProvideScrollTilt
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSegmented
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.RollingText
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SectionHeader
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SkeletonBlock
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SkeletonHandoff
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatTile
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PlatformShare
import com.nakibul.hassan.reelsblocker.core.model.StatsSummary
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun StatsRoute(viewModel: StatsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatsScreen(state = state, onEvent = viewModel::onEvent)
}

@Composable
fun StatsScreen(
    state: StatsUiState,
    onEvent: (StatsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        val scroll = rememberScrollState()
        ProvideScrollTilt(scroll) {
            Column(
                modifier =
                    Modifier
                        // Same insets a Scaffold would apply: never draw under the status or navigation bar.
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .verticalScroll(scroll)
                        .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = if (LocalReelsWindow.current.twoPane) {
                        Modifier.widthIn(
                            max = WIDE_MAX_WIDTH.dp
                        )
                    } else {
                        Modifier.readableWidth()
                    },
                    verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
                ) {
                    Text(
                        text = stringResource(R.string.feature_stats_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(vertical = ReelsTokens.spacing.sm).semantics { heading() }
                    )
                    RangeSelector(state.range, onEvent)
                    SkeletonHandoff(state.loading, skeleton = { StatsSkeleton() }) { StatsContent(state, onEvent) }
                }
                Spacer(Modifier.height(LocalBottomBarInset.current))
            }
        }
    }
}

/** Everything under the range selector. */
@Composable
private fun StatsContent(
    state: StatsUiState,
    onEvent: (StatsEvent) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
        val summary = state.summary
        if (summary == null || state.isEmpty) {
            EmptyState()
        } else {
            StreakCard(summary.streakDays)
            Totals(summary)
            val blocked = state.metric == ChartMetric.Blocked
            val title =
                if (blocked) R.string.feature_stats_chart_title_blocked else R.string.feature_stats_chart_title
            val none =
                if (blocked) R.string.feature_stats_chart_none_blocked else R.string.feature_stats_chart_none
            SectionHeader(stringResource(title))
            ReelsCard {
                ReelsSegmented(
                    options =
                        listOf(
                            stringResource(R.string.feature_stats_metric_watched),
                            stringResource(R.string.feature_stats_metric_blocked)
                        ),
                    selected = ChartMetric.entries.indexOf(state.metric),
                    onSelect = { onEvent(StatsEvent.SelectMetric(ChartMetric.entries[it])) },
                    modifier = Modifier.padding(bottom = ReelsTokens.spacing.md)
                )
                val total = if (blocked) summary.totalBlocked else summary.totalWatched
                if (total == 0) {
                    // An all-zero chart is an empty box; say what it means instead.
                    Text(
                        stringResource(none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    DailyChart(summary.days, state.metric, state.selected, onEvent)
                }
            }
        }
    }
}

/** The streak, the four totals and the chart, as grey blocks. */
@Composable
private fun StatsSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
        SkeletonBlock(Modifier.fillMaxWidth().height(SKELETON_STREAK.dp))
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                repeat(2) { SkeletonBlock(Modifier.weight(1f).height(SKELETON_TILE.dp)) }
            }
        }
        SkeletonBlock(Modifier.fillMaxWidth().height(SKELETON_CHART.dp))
    }
}

private const val SKELETON_STREAK = 92
private const val SKELETON_TILE = 132
private const val SKELETON_CHART = 260
private const val FULL_HEART_DAYS = 7

@Composable
private fun RangeSelector(
    range: StatsRange,
    onEvent: (StatsEvent) -> Unit
) {
    ReelsSegmented(
        options = listOf(stringResource(R.string.feature_stats_week), stringResource(R.string.feature_stats_month)),
        selected = StatsRange.entries.indexOf(range),
        onSelect = { onEvent(StatsEvent.SelectRange(StatsRange.entries[it])) }
    )
}

@Composable
private fun StreakCard(days: Int) {
    val colors = MaterialTheme.colorScheme
    ReelsCard(selected = days > 0) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.lg)
        ) {
            IconBadge(
                icon = ReelsIcons.Flame,
                container = if (days > 0) colors.primary else colors.onSurface.copy(alpha = GLASS_FILL_ALPHA),
                content = if (days > 0) colors.onPrimary else colors.onSurfaceVariant,
                size = ReelsSizes.badgeLarge
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
                if (days > 0) {
                    RollingText(
                        pluralStringResource(R.plurals.feature_stats_streak, days, days),
                        MaterialTheme.typography.titleLarge
                    )
                    Text(
                        stringResource(R.string.feature_stats_streak_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    Text(
                        stringResource(R.string.feature_stats_streak_none),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        stringResource(R.string.feature_stats_streak_none_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            // Fills over a week's streak.
            LiquidHeart(
                level = days.toFloat() / FULL_HEART_DAYS,
                description =
                    stringResource(
                        R.string.feature_stats_heart,
                        days.coerceAtMost(FULL_HEART_DAYS),
                        FULL_HEART_DAYS
                    )
            )
        }
    }
}

@Composable
private fun Totals(summary: StatsSummary) {
    val instagram = summary.instagram
    val facebook = summary.facebook
    val tiktok = summary.tiktok
    // Only once Instagram or Facebook shows up: a YouTube-only user sees no split.
    val showInstagram = instagram.seen
    val showFacebook = facebook.seen
    val showTikTok = tiktok.seen
    val split = showInstagram || showFacebook || showTikTok

    @Composable
    fun <T> splitOf(
        total: T,
        part: (PlatformShare) -> T,
        minus: (T, T) -> T,
        text: @Composable (T) -> String
    ): String? {
        if (!split) return null
        val lines =
            buildList {
                val others = listOf(instagram, facebook, tiktok).fold(total) { rest, share -> minus(rest, part(share)) }
                add(R.string.feature_stats_app_youtube to others)
                if (showInstagram) add(R.string.feature_stats_app_instagram to part(instagram))
                if (showFacebook) add(R.string.feature_stats_app_facebook to part(facebook))
                if (showTikTok) add(R.string.feature_stats_app_tiktok to part(tiktok))
            }
        return lines
            .map { (app, value) -> stringResource(R.string.feature_stats_split_line, stringResource(app), text(value)) }
            .joinToString("\n")
    }
    val tiles: List<@Composable (Modifier) -> Unit> =
        listOf(
            {
                StatTile(
                    summary.totalWatched.toString(),
                    stringResource(R.string.feature_stats_watched),
                    ReelsIcons.Counter,
                    it,
                    detail = splitOf(summary.totalWatched, { it.watched }, Int::minus) { it.toString() }
                )
            },
            {
                StatTile(
                    watchTimeText(summary.totalWatchTime),
                    stringResource(R.string.feature_stats_time),
                    ReelsIcons.Timer,
                    it,
                    detail = splitOf(summary.totalWatchTime, { it.watchTime }, Duration::minus) { watchTimeText(it) }
                )
            },
            {
                StatTile(
                    summary.totalBlocked.toString(),
                    stringResource(R.string.feature_stats_blocked),
                    ReelsIcons.Block,
                    it,
                    detail = splitOf(summary.totalBlocked, { it.blocked }, Int::minus) { it.toString() }
                )
            },
            {
                StatTile(
                    summary.totalLocks.toString(),
                    stringResource(R.string.feature_stats_locks),
                    ReelsIcons.Lock,
                    it
                )
            }
        )
    // Large screens: one row of four. Phones: two rows of two.
    val perRow = if (LocalReelsWindow.current.twoPane) tiles.size else 2
    Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
        tiles.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
            }
        }
    }
}

/** True once the app has shown up in this range. */
private val PlatformShare.seen: Boolean get() = watched > 0 || blocked > 0 || !watchTime.isZero

@Composable
private fun watchTimeText(duration: Duration): String {
    val minutes = duration.toMinutes()
    return if (minutes < MINUTES_PER_HOUR) {
        stringResource(R.string.feature_stats_minutes, minutes.toInt())
    } else {
        stringResource(
            R.string.feature_stats_hours,
            (minutes / MINUTES_PER_HOUR).toInt(),
            (minutes % MINUTES_PER_HOUR).toInt()
        )
    }
}

/** 7 days: weekday initials on every bar. 30 days: a date label on every 5th bar, counted from today. */
@Composable
private fun DailyChart(
    days: List<DailyStats>,
    metric: ChartMetric,
    selected: Int?,
    onEvent: (StatsEvent) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    val weekly = days.size <= WEEK
    val bars =
        days.mapIndexed { index, day ->
            val value = if (metric == ChartMetric.Blocked) day.shortsBlocked else day.shortsWatched
            val blocked = metric == ChartMetric.Blocked
            val plural =
                if (blocked) R.plurals.feature_stats_chart_value_blocked else R.plurals.feature_stats_chart_value
            val count = pluralStringResource(plural, value, value)
            BarDatum(
                value = value.toFloat(),
                label =
                    when {
                        weekly -> day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                        (days.lastIndex - index) % LABEL_EVERY == 0 -> day.date.dayOfMonth.toString()
                        else -> ""
                    },
                valueText = count,
                description = stringResource(R.string.feature_stats_chart_day, day.date.format(dateFormat), count)
            )
        }
    BarChart(
        bars = bars,
        selected = selected,
        onSelect = { onEvent(StatsEvent.SelectDay(it)) },
        summary = stringResource(R.string.feature_stats_chart_hint)
    )
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = ReelsTokens.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        HeroIcon(ReelsIcons.BarChart)
        Text(
            stringResource(R.string.feature_stats_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.feature_stats_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private const val MINUTES_PER_HOUR = 60L
private const val WIDE_MAX_WIDTH = 1000
private const val WEEK = 7
private const val LABEL_EVERY = 5

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Composable
private fun StatsPreview() {
    val today = LocalDate.of(2026, 12, 1)
    val days = (6 downTo 0).map {
        DailyStats(
            today.minusDays(it.toLong()),
            shortsWatched = listOf(12, 9, 7, 10, 4, 3, 2)[
                6 -
                    it
            ],
            shortsBlocked = 5
        )
    }
    ReelsTheme {
        StatsScreen(
            state =
                StatsUiState(
                    loading = false,
                    summary =
                        StatsSummary(
                            days,
                            47,
                            Duration.ofMinutes(83),
                            35,
                            1,
                            streakDays = 4,
                            instagram = PlatformShare(17, Duration.ofMinutes(25), 12)
                        ),
                    selected = 6
                ),
            onEvent = {}
        )
    }
}
