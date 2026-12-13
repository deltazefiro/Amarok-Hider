package deltazero.amarok.calendar

import java.io.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import java.time.temporal.TemporalAmount
import java.util.UUID

enum class Repeat {
  NONE,
  DAILY,
  WEEKLY,
  MONTHLY,
  YEARLY,
}

enum class Reminder(val lead: TemporalAmount) {
  NONE(Duration.ZERO),
  AT_START(Duration.ZERO),
  TEN_MINUTES(Duration.ofMinutes(10)),
  HOUR(Duration.ofHours(1)),
  DAY(Period.ofDays(1)),
}

data class CalendarEvent(
  val id: String = UUID.randomUUID().toString(),
  val title: String = "",
  val date: LocalDate,
  val start: LocalTime? = null,
  val end: LocalTime? = null,
  val repeat: Repeat = Repeat.NONE,
  val reminder: Reminder = Reminder.NONE,
) : Serializable {
  fun occursOn(day: LocalDate): Boolean =
    day >= date &&
      when (repeat) {
        Repeat.NONE -> date == day
        Repeat.DAILY -> true
        Repeat.WEEKLY -> date.dayOfWeek == day.dayOfWeek
        Repeat.MONTHLY -> date.dayOfMonth == day.dayOfMonth
        Repeat.YEARLY -> date.month == day.month && date.dayOfMonth == day.dayOfMonth
      }

  fun startOn(day: LocalDate) = day.atTime(start ?: LocalTime.of(9, 0))

  fun triggerOn(day: LocalDate, zone: ZoneId): Instant =
    startOn(day).atZone(zone).minus(reminder.lead).toInstant()

  fun nextReminderDate(after: Instant, zone: ZoneId): LocalDate? {
    if (reminder == Reminder.NONE) return null
    var day = maxOf(date, after.atZone(zone).toLocalDate())
    while (true) {
      if (occursOn(day) && triggerOn(day, zone) > after) return day
      if (repeat == Repeat.NONE) return null
      day = day.plusDays(1)
    }
  }
}
