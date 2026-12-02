package com.nakibul.hassan.reelsblocker.feature.schedule

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.HeroIcon
import com.nakibul.hassan.reelsblocker.core.designsystem.component.PrimaryButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsTopBar
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SettingsRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SwitchRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.component.rememberGlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.TimePickerDialog
import com.nakibul.hassan.reelsblocker.core.ui.formatTime
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun ScheduleRoute(
    onBack: () -> Unit,
    viewModel: ScheduleViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScheduleScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack)
}

@Composable
fun ScheduleScreen(
    state: ScheduleUiState,
    onEvent: (ScheduleEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbar = remember { SnackbarHostState() }
    val commitmentText = stringResource(UiR.string.core_ui_commitment_active)
    LaunchedEffect(state.commitmentBlocked) {
        if (state.commitmentBlocked) {
            snackbar.showSnackbar(commitmentText)
            onEvent(ScheduleEvent.MessageShown)
        }
    }
    val glass = rememberGlassState()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReelsTopBar(
                stringResource(R.string.feature_schedule_title),
                stringResource(UiR.string.core_ui_back),
                onBack,
                glass = glass
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding())
                    .padding(horizontal = ReelsTokens.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .glassSource(glass)
                        .verticalScroll(rememberScrollState())
                        .padding(top = padding.calculateTopPadding())
                        .readableWidth()
                        .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
            ) {
                Text(
                    stringResource(R.string.feature_schedule_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!state.loading && state.schedules.isEmpty()) EmptyState()
                state.schedules.forEachIndexed { index, schedule -> ScheduleCard(index, schedule, onEvent) }
            }
            PrimaryButton(
                text = stringResource(R.string.feature_schedule_add),
                onClick = { onEvent(ScheduleEvent.Add) },
                modifier = Modifier.readableWidth().padding(vertical = ReelsTokens.spacing.lg)
            )
        }
    }
    state.draft?.let { DraftDialog(it, onEvent) }
    state.draft?.let { draft ->
        state.picking?.let { field ->
            TimePickerDialog(
                title = stringResource(
                    if (field ==
                        TimeField.Start
                    ) {
                        R.string.feature_schedule_pick_start
                    } else {
                        R.string.feature_schedule_pick_end
                    }
                ),
                initial = if (field == TimeField.Start) draft.start else draft.end,
                onConfirm = { onEvent(ScheduleEvent.SetTime(it)) },
                onDismiss = { onEvent(ScheduleEvent.Pick(null)) }
            )
        }
    }
    PinPromptDialog(state.pinPrompt, onSubmit = {
        onEvent(ScheduleEvent.SubmitPin(it))
    }, onDismiss = { onEvent(ScheduleEvent.DismissPin) })
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = ReelsTokens.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        HeroIcon(ReelsIcons.Calendar)
        Text(
            stringResource(R.string.feature_schedule_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.feature_schedule_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ScheduleCard(
    index: Int,
    schedule: Schedule,
    onEvent: (ScheduleEvent) -> Unit
) {
    ReelsCard(onClick = { onEvent(ScheduleEvent.Edit(index)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
                Text(
                    timeText(schedule),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    daysText(schedule.days),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (schedule.isOvernight) {
                    Text(
                        stringResource(R.string.feature_schedule_overnight),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = { onEvent(ScheduleEvent.Delete(index)) }) {
                Icon(
                    painterResource(ReelsIcons.Delete),
                    contentDescription = stringResource(R.string.feature_schedule_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun timeText(schedule: Schedule): String =
    if (schedule.isAllDay) {
        stringResource(R.string.feature_schedule_all_day)
    } else {
        stringResource(R.string.feature_schedule_range, formatTime(schedule.start), formatTime(schedule.end))
    }

/** Week order follows the locale (Sunday first in the US, Monday in most of Europe). */
private fun orderedDays(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L until DAYS_IN_WEEK).map { first.plus(it) }
}

@Composable
private fun daysText(days: Set<DayOfWeek>): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (days) {
        DayOfWeek.entries.toSet() -> stringResource(R.string.feature_schedule_every_day)

        ScheduleDraft.WEEKDAYS -> stringResource(R.string.feature_schedule_weekdays)

        setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> stringResource(R.string.feature_schedule_weekends)

        else -> orderedDays(locale).filter {
            it in days
        }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }
}

@Composable
private fun DraftDialog(
    draft: ScheduleDraft,
    onEvent: (ScheduleEvent) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = { onEvent(ScheduleEvent.CancelDraft) },
        title = {
            Text(
                stringResource(
                    if (draft.index ==
                        null
                    ) {
                        R.string.feature_schedule_new_title
                    } else {
                        R.string.feature_schedule_edit_title
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                Text(stringResource(R.string.feature_schedule_days), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs)) {
                    orderedDays(locale).forEach { day ->
                        FilterChip(
                            selected = day in draft.days,
                            onClick = { onEvent(ScheduleEvent.ToggleDay(day)) },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                        )
                    }
                }
                if (!draft.isValid) {
                    Text(
                        stringResource(R.string.feature_schedule_need_day),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                SwitchRow(
                    title = stringResource(R.string.feature_schedule_all_day),
                    checked = draft.allDay,
                    onCheckedChange = { onEvent(ScheduleEvent.SetAllDay(it)) }
                )
                if (!draft.allDay) {
                    SettingsRow(
                        title = stringResource(R.string.feature_schedule_starts),
                        subtitle = formatTime(draft.start),
                        onClick = { onEvent(ScheduleEvent.Pick(TimeField.Start)) }
                    )
                    SettingsRow(
                        title = stringResource(R.string.feature_schedule_ends),
                        subtitle =
                            if (draft.end < draft.start) {
                                formatTime(draft.end) + " · " + stringResource(R.string.feature_schedule_overnight)
                            } else {
                                formatTime(draft.end)
                            },
                        onClick = { onEvent(ScheduleEvent.Pick(TimeField.End)) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ScheduleEvent.Save) },
                enabled = draft.isValid,
                modifier = Modifier.heightIn(min = ReelsTokens.spacing.minTouchTarget)
            ) { Text(stringResource(UiR.string.core_ui_save)) }
        },
        dismissButton = {
            TextButton(onClick = {
                onEvent(ScheduleEvent.CancelDraft)
            }) { Text(stringResource(UiR.string.core_ui_cancel)) }
        }
    )
}

private const val DAYS_IN_WEEK = 7L

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SchedulePreview() {
    ReelsTheme {
        ScheduleScreen(
            state =
                ScheduleUiState(
                    loading = false,
                    schedules =
                        listOf(
                            Schedule(ScheduleDraft.WEEKDAYS, LocalTime.of(9, 0), LocalTime.of(17, 0)),
                            Schedule(DayOfWeek.entries.toSet(), LocalTime.of(22, 0), LocalTime.of(7, 0))
                        )
                ),
            onEvent = {},
            onBack = {}
        )
    }
}
