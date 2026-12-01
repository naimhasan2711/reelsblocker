package com.nakibul.hassan.reelsblocker.core.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Human duration with the two largest units: "2 days 3 hours", "1 hour 5 minutes", "45 minutes".
 * Anything under a minute reads as "1 minute" so a running lock never says "0 minutes".
 */
@Composable
fun readableDuration(duration: Duration): String {
    val days = duration.toDays().toInt()
    // toHoursPart()/toMinutesPart() need API 31; minSdk is 26.
    val hours = (duration.toHours() % HOURS_PER_DAY).toInt()
    val minutes = maxOf((duration.toMinutes() % MINUTES_PER_HOUR).toInt(), if (duration.toMinutes() == 0L) 1 else 0)
    val parts =
        buildList {
            if (days > 0) add(pluralStringResource(R.plurals.core_ui_duration_days, days, days))
            if (hours > 0) add(pluralStringResource(R.plurals.core_ui_duration_hours, hours, hours))
            if (minutes > 0 &&
                days == 0
            ) {
                add(pluralStringResource(R.plurals.core_ui_duration_minutes, minutes, minutes))
            }
        }.take(2)
    return if (parts.size == 2) stringResource(R.string.core_ui_duration_join, parts[0], parts[1]) else parts.first()
}

/** Local time in the user's locale style ("9:00 AM" / "09:00"). */
fun formatTime(time: LocalTime): String = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** Material 3 time picker in a dialog; follows the system 12/24-hour setting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    title: String,
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit
) {
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val state = rememberTimePickerState(initial.hour, initial.minute, is24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.core_ui_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.core_ui_cancel)) } }
    )
}

private const val HOURS_PER_DAY = 24L
private const val MINUTES_PER_HOUR = 60L
