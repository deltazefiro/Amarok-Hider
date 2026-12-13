package deltazero.amarok.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
internal fun CalendarDayCell(
  date: LocalDate,
  selected: Boolean,
  today: Boolean,
  marked: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val locale = LocalConfiguration.current.locales[0]
  val dateLabel =
    remember(date, locale) {
      date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    }
  val description =
    listOfNotNull(
        dateLabel,
        if (today) stringResource(R.string.calendar_today) else null,
        if (marked) stringResource(R.string.calendar_has_events) else null,
      )
      .joinToString(", ")
  Box(
    Modifier.fillMaxWidth()
      .height(48.dp)
      .clip(CircleShape)
      .selectable(selected, onClick = onClick)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier.size(42.dp)
        .then(
          when {
            selected -> Modifier.background(colors.primaryContainer, CircleShape)
            today -> Modifier.border(1.dp, colors.onSurfaceVariant, CircleShape)
            else -> Modifier
          }
        ),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        date.dayOfMonth.toString(),
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) colors.onPrimaryContainer else colors.onSurface,
      )
      if (marked) {
        Spacer(
          Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 4.dp)
            .size(5.dp)
            .background(
              if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
              CircleShape,
            )
        )
      }
    }
  }
}

@Composable
internal fun MonthDialog(month: YearMonth, onDismiss: () -> Unit, onJump: (YearMonth) -> Unit) {
  val locale = LocalConfiguration.current.locales[0]
  var input by rememberSaveable { mutableStateOf(month.year.toString()) }
  val year = input.toIntOrNull()?.takeIf { it in 1900..2100 }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.calendar_jump)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
          value = input,
          onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) input = it },
          label = { Text(stringResource(R.string.calendar_year)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          isError = year == null,
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
        Month.values().toList().chunked(3).forEach { months ->
          Row {
            for (item in months) {
              val active = item == month.month && year == month.year
              TextButton(
                enabled = year != null,
                onClick = { year?.let { onJump(YearMonth.of(it, item)) } },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp),
                colors =
                  if (active) ButtonDefaults.filledTonalButtonColors()
                  else ButtonDefaults.textButtonColors(),
              ) {
                Text(item.getDisplayName(TextStyle.SHORT_STANDALONE, locale))
              }
            }
          }
        }
        Text(
          stringResource(R.string.calendar_about),
          modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
