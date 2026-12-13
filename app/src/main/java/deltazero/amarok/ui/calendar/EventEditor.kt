@file:OptIn(ExperimentalMaterial3Api::class)

package deltazero.amarok.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Repeat as RepeatIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import deltazero.amarok.R
import deltazero.amarok.calendar.CalendarEvent
import deltazero.amarok.calendar.Reminder
import deltazero.amarok.calendar.Repeat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val Repeat.label: Int
  get() =
    when (this) {
      Repeat.NONE -> R.string.calendar_repeat_none
      Repeat.DAILY -> R.string.calendar_repeat_daily
      Repeat.WEEKLY -> R.string.calendar_repeat_weekly
      Repeat.MONTHLY -> R.string.calendar_repeat_monthly
      Repeat.YEARLY -> R.string.calendar_repeat_yearly
    }

internal val Reminder.label: Int
  get() =
    when (this) {
      Reminder.NONE -> R.string.calendar_reminder_none
      Reminder.AT_START -> R.string.calendar_reminder_start
      Reminder.TEN_MINUTES -> R.string.calendar_reminder_ten_minutes
      Reminder.HOUR -> R.string.calendar_reminder_hour
      Reminder.DAY -> R.string.calendar_reminder_day
    }

private enum class EditorDialog {
  DATE,
  START,
  END,
  DELETE,
}

@Composable
internal fun EventEditor(
  initial: CalendarEvent,
  isNew: Boolean,
  onDismiss: () -> Unit,
  onSave: (CalendarEvent) -> Unit,
  onDelete: () -> Unit,
) {
  var title by rememberSaveable { mutableStateOf(initial.title) }
  var date by rememberSaveable { mutableStateOf(initial.date) }
  var allDay by rememberSaveable { mutableStateOf(initial.start == null) }
  var start by rememberSaveable { mutableStateOf(initial.start ?: LocalTime.of(9, 0)) }
  var end by rememberSaveable { mutableStateOf(initial.end ?: LocalTime.of(10, 0)) }
  var repeat by rememberSaveable { mutableStateOf(initial.repeat) }
  var reminder by rememberSaveable { mutableStateOf(initial.reminder) }
  var dialog by rememberSaveable { mutableStateOf<EditorDialog?>(null) }
  val series = !isNew && initial.repeat != Repeat.NONE
  val invalidTime = !allDay && end <= start

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    val focus = LocalFocusManager.current
    fun open(target: EditorDialog) {
      focus.clearFocus()
      dialog = target
    }

    Surface(Modifier.fillMaxSize()) {
      Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopAppBar(
          title = {
            Text(
              stringResource(
                if (isNew) R.string.calendar_editor_new else R.string.calendar_editor_edit
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          navigationIcon = {
            IconButton(onClick = onDismiss) {
              Icon(Icons.Rounded.Close, stringResource(R.string.cancel))
            }
          },
          actions = {
            Button(
              enabled = title.isNotBlank() && !invalidTime,
              onClick = {
                onSave(
                  initial.copy(
                    title = title.trim(),
                    date = date,
                    repeat = repeat,
                    reminder = reminder,
                    start = if (allDay) null else start,
                    end = if (allDay) null else end,
                  )
                )
              },
            ) {
              Text(stringResource(R.string.calendar_editor_save))
            }
          },
        )
        Column(
          Modifier.widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp)
        ) {
          if (series) EditorNote(stringResource(R.string.calendar_editor_series))
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(stringResource(R.string.calendar_editor_title)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          )
          ListItem(
            modifier = Modifier.clickable(role = Role.Button) { open(EditorDialog.DATE) },
            leadingContent = { Icon(Icons.Rounded.CalendarToday, null) },
            overlineContent = { Text(stringResource(R.string.calendar_editor_date)) },
            headlineContent = {
              val locale = LocalConfiguration.current.locales[0]
              Text(
                date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
              )
            },
          )
          ListItem(
            modifier = Modifier.toggleable(allDay, role = Role.Switch) { allDay = it },
            headlineContent = { Text(stringResource(R.string.calendar_all_day)) },
            trailingContent = { Switch(checked = allDay, onCheckedChange = null) },
          )
          if (!allDay) {
            Row(
              Modifier.padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              TimeField(R.string.calendar_editor_start, start) { open(EditorDialog.START) }
              TimeField(R.string.calendar_editor_end, end) { open(EditorDialog.END) }
            }
            if (invalidTime)
              EditorNote(stringResource(R.string.calendar_editor_invalid_time), error = true)
          }
          HorizontalDivider(Modifier.padding(16.dp))
          EditorMenu(
            R.string.calendar_editor_repeat,
            Icons.Rounded.RepeatIcon,
            repeat,
            Repeat.entries,
            Repeat::label,
          ) {
            repeat = it
          }
          EditorMenu(
            R.string.calendar_editor_reminder,
            Icons.Rounded.NotificationsNone,
            reminder,
            Reminder.entries,
            Reminder::label,
          ) {
            reminder = it
          }
          if (allDay && reminder != Reminder.NONE) {
            EditorNote(
              stringResource(R.string.calendar_editor_reminder_base, formatTime(LocalTime.of(9, 0)))
            )
          }
          if (reminder != Reminder.NONE)
            EditorNote(stringResource(R.string.calendar_reminder_delay))
          if (!isNew) {
            TextButton(onClick = { open(EditorDialog.DELETE) }, modifier = Modifier.padding(8.dp)) {
              Text(
                stringResource(R.string.calendar_editor_delete_event),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }

  val close = { dialog = null }
  when (dialog) {
    EditorDialog.DATE -> EventDatePicker(date, close) { date = it }
    EditorDialog.START ->
      EventTimePicker(R.string.calendar_editor_start, start, close) { start = it }
    EditorDialog.END -> EventTimePicker(R.string.calendar_editor_end, end, close) { end = it }
    EditorDialog.DELETE ->
      AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.calendar_editor_delete_event)) },
        text = {
          val message =
            if (series) R.string.calendar_editor_delete_series
            else R.string.calendar_editor_delete_confirm
          Text(
            stringResource(message, initial.title),
            Modifier.verticalScroll(rememberScrollState()),
          )
        },
        confirmButton = {
          TextButton(onClick = onDelete) {
            Text(
              stringResource(R.string.calendar_editor_delete),
              color = MaterialTheme.colorScheme.error,
            )
          }
        },
        dismissButton = { CancelButton(close) },
      )
    null -> Unit
  }
}

@Composable
private fun EditorNote(text: String, error: Boolean = false) {
  Text(
    text,
    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    style = MaterialTheme.typography.bodySmall,
    color =
      if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun <T> EditorMenu(
  title: Int,
  icon: ImageVector,
  value: T,
  options: List<T>,
  label: (T) -> Int,
  onSelect: (T) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val focus = LocalFocusManager.current
  ListItem(
    modifier =
      Modifier.clickable(role = Role.Button) {
        focus.clearFocus()
        expanded = true
      },
    leadingContent = { Icon(icon, null) },
    headlineContent = { Text(stringResource(title)) },
    supportingContent = { Text(stringResource(label(value))) },
    trailingContent = {
      Box {
        Icon(Icons.Rounded.ArrowDropDown, null)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
          options.forEach { option ->
            DropdownMenuItem(
              text = { Text(stringResource(label(option))) },
              onClick = {
                expanded = false
                onSelect(option)
              },
            )
          }
        }
      }
    },
  )
}
