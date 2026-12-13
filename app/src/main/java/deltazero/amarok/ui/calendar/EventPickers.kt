@file:OptIn(ExperimentalMaterial3Api::class)

package deltazero.amarok.ui.calendar

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import java.time.LocalDate
import java.time.LocalTime
import java.util.Date
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Composable
internal fun formatTime(time: LocalTime): String {
  // Format a wall-clock time without applying a date's daylight saving rules.
  val formatter = DateFormat.getTimeFormat(LocalContext.current)
  formatter.timeZone = TimeZone.getTimeZone("UTC")
  return formatter.format(Date(time.toSecondOfDay() * 1000L))
}

@Composable
internal fun RowScope.TimeField(label: Int, time: LocalTime, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    modifier = Modifier.weight(1f),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(Modifier.padding(12.dp)) {
      Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
      Text(formatTime(time), style = MaterialTheme.typography.titleLarge)
    }
  }
}

@Composable
internal fun EventDatePicker(date: LocalDate, close: () -> Unit, onPick: (LocalDate) -> Unit) {
  val state =
    rememberDatePickerState(TimeUnit.DAYS.toMillis(date.toEpochDay()), yearRange = 1900..2100)
  val selected = state.selectedDateMillis
  DatePickerDialog(
    onDismissRequest = close,
    confirmButton = {
      TextButton(
        enabled = selected != null,
        onClick = {
          if (selected != null) onPick(LocalDate.ofEpochDay(TimeUnit.MILLISECONDS.toDays(selected)))
          close()
        },
      ) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = { CancelButton(close) },
  ) {
    DatePicker(state, Modifier.verticalScroll(rememberScrollState()))
  }
}

@Composable
internal fun EventTimePicker(
  title: Int,
  time: LocalTime,
  close: () -> Unit,
  onPick: (LocalTime) -> Unit,
) {
  val state =
    rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(LocalContext.current))
  val compact = LocalWindowInfo.current.containerDpSize.height < 520.dp
  var input by rememberSaveable { mutableStateOf(compact) }
  TimePickerDialog(
    onDismissRequest = close,
    title = { Text(stringResource(title)) },
    modeToggleButton = {
      TimePickerDialogDefaults.DisplayModeToggle(
        onDisplayModeChange = { input = !input },
        displayMode = if (input) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker,
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          val picked = LocalTime.of(state.hour, state.minute)
          onPick(picked)
          close()
        }
      ) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = { CancelButton(close) },
  ) {
    if (input) TimeInput(state) else TimePicker(state)
  }
}

@Composable
internal fun CancelButton(onClick: () -> Unit) {
  TextButton(onClick = onClick) { Text(stringResource(R.string.cancel)) }
}
