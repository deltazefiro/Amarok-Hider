package deltazero.amarok.ui.calendar

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.daysOfWeek
import deltazero.amarok.R
import deltazero.amarok.calendar.CalendarEvent
import deltazero.amarok.calendar.Reminder
import deltazero.amarok.calendar.Repeat
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarScreen(
  model: CalendarViewModel,
  initialDate: LocalDate,
  onReminder: () -> Unit,
  onDismissDisguise: () -> Unit,
  showYearHint: Boolean,
  onDisableYearHint: () -> Unit,
) {
  var hintVisible by rememberSaveable { mutableStateOf(showYearHint) }
  var yearCenter by remember { mutableFloatStateOf(0f) }
  BackHandler(enabled = hintVisible) { hintVisible = false }
  val locale = LocalConfiguration.current.locales[0]
  val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
  val today by
    produceState(LocalDate.now()) {
      while (true) {
        delay(60_000)
        value = LocalDate.now()
      }
    }
  var selection by rememberSaveable { mutableStateOf(initialDate) }
  val state =
    rememberCalendarState(
      startMonth = YearMonth.of(1900, 1),
      endMonth = YearMonth.of(2100, 12),
      firstVisibleMonth = YearMonth.from(initialDate),
      firstDayOfWeek = firstDay,
    )
  val month = state.firstVisibleMonth.yearMonth
  val selected =
    when (month) {
      YearMonth.from(selection) -> selection
      YearMonth.from(today) -> today
      else -> month.atDay(1)
    }
  val events by model.events.collectAsState(emptyList())
  val agenda =
    remember(events, selected) {
      events.filter { it.occursOn(selected) }.sortedWith(compareBy({ it.start }, { it.title }))
    }
  val list = rememberLazyListState()
  val scope = rememberCoroutineScope()
  var showJump by rememberSaveable { mutableStateOf(false) }
  fun jump(day: LocalDate) {
    selection = day
    scope.launch {
      list.scrollToItem(0)
      state.scrollToMonth(YearMonth.from(day))
    }
  }

  LaunchedEffect(model.saved) {
    val event = model.saved ?: return@LaunchedEffect
    model.saved = null
    if (!event.occursOn(selected)) jump(event.date)
    if (event.reminder != Reminder.NONE) onReminder()
  }

  val monthFormat =
    remember(locale) {
      DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale)
    }
  val dayFormat =
    remember(locale) {
      DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMEEEEd"), locale)
    }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(
            Modifier.clip(MaterialTheme.shapes.small)
              .combinedClickable(
                onClickLabel = stringResource(R.string.calendar_jump),
                onClick = {
                  hintVisible = false
                  showJump = true
                },
                onLongClick = onDismissDisguise,
              )
              .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CalendarTitle(
              label = month.atDay(1).format(monthFormat),
              year = month.year.toString(),
              highlight = hintVisible,
              onYearCenter = { yearCenter = it },
              modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Default.ArrowDropDown, null)
          }
        },
        actions = {
          TextButton(
            onClick = {
              hintVisible = false
              jump(LocalDate.now())
            }
          ) {
            Text(stringResource(R.string.calendar_today))
          }
        },
      )
    },
    floatingActionButton = {
      if (hintVisible) return@Scaffold
      FloatingActionButton(
        onClick = {
          val start =
            if (selected == today) LocalTime.of((LocalTime.now().hour + 1).coerceAtMost(23), 0)
            else LocalTime.of(9, 0)
          val end = if (start.hour == 23) LocalTime.of(23, 59) else start.plusHours(1)
          model.editing.value = CalendarEvent(date = selected, start = start, end = end)
        }
      ) {
        Icon(Icons.Default.Add, stringResource(R.string.calendar_add_event))
      }
    },
  ) { padding ->
    LazyColumn(
      state = list,
      modifier =
        Modifier.padding(padding).fillMaxSize().then(
          if (hintVisible) Modifier.clearAndSetSemantics {} else Modifier
        ),
      contentPadding = PaddingValues(bottom = 96.dp),
    ) {
      item {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
          Row(Modifier.padding(vertical = 8.dp)) {
            daysOfWeek(firstDay).forEach { day ->
              Text(
                day.getDisplayName(TextStyle.SHORT, locale),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
              )
            }
          }
          HorizontalCalendar(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            dayContent = { day ->
              val date = day.date
              if (day.position == DayPosition.MonthDate) {
                val marked = remember(date, events) { events.any { it.occursOn(date) } }
                CalendarDayCell(date, date == selected, date == today, marked) { selection = date }
              } else {
                Spacer(Modifier.height(48.dp))
              }
            },
          )
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        Text(
          selected.format(dayFormat),
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
          style = MaterialTheme.typography.titleMedium,
        )
      }
      if (agenda.isEmpty()) {
        item {
          Text(
            stringResource(R.string.calendar_empty),
            Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
      items(agenda, key = { it.id }) { event -> AgendaItem(event) { model.editing.value = event } }
    }
    if (hintVisible) {
      CalendarYearHint(
        yearCenter = yearCenter,
        onDismiss = { hintVisible = false },
        onDontShowAgain = {
          hintVisible = false
          onDisableYearHint()
        },
        modifier = Modifier.padding(top = padding.calculateTopPadding()),
      )
    }
  }

  if (showJump)
    MonthDialog(month, onDismiss = { showJump = false }) {
      showJump = false
      jump(if (it == YearMonth.from(today)) today else it.atDay(1))
    }
  val editing by model.editing.collectAsState()
  editing?.let { event ->
    key(event.id) {
      EventEditor(
        initial = event,
        isNew = event.title.isEmpty(),
        onDismiss = { model.editing.value = null },
        onSave = model::commit,
        onDelete = { model.commit(null) },
      )
    }
  }
  if (model.error) {
    AlertDialog(
      onDismissRequest = { model.error = false },
      text = { Text(stringResource(R.string.calendar_error)) },
      confirmButton = {
        TextButton(onClick = { model.error = false }) { Text(stringResource(R.string.ok)) }
      },
    )
  }
}

@Composable
private fun AgendaItem(event: CalendarEvent, onClick: () -> Unit) {
  val time =
    if (event.start == null || event.end == null) stringResource(R.string.calendar_all_day)
    else "${formatTime(event.start)} – ${formatTime(event.end)}"
  ListItem(
    modifier =
      Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    headlineContent = { Text(event.title) },
    supportingContent = { Text(time) },
    leadingContent = {
      Box(
        Modifier.size(width = 4.dp, height = 36.dp)
          .background(MaterialTheme.colorScheme.primary, CircleShape)
      )
    },
    trailingContent = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (event.repeat != Repeat.NONE)
          Icon(Icons.Outlined.Repeat, stringResource(event.repeat.label), Modifier.size(20.dp))
        if (event.reminder != Reminder.NONE)
          Icon(
            Icons.Outlined.Notifications,
            stringResource(event.reminder.label),
            Modifier.size(20.dp),
          )
      }
    },
  )
}
