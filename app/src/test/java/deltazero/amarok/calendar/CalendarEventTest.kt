package deltazero.amarok.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEventTest {
  @Test
  fun dayBeforeAllDayEventKeepsNineAmAcrossDaylightSavingChange() {
    val zone = ZoneId.of("America/New_York")
    val event = CalendarEvent(date = LocalDate.of(2026, 3, 8), reminder = Reminder.DAY)

    val day = requireNotNull(event.nextReminderDate(Instant.parse("2026-03-01T00:00:00Z"), zone))
    val trigger = event.triggerOn(day, zone)

    assertEquals(LocalDate.of(2026, 3, 7).atTime(9, 0).atZone(zone).toInstant(), trigger)
  }

  @Test
  fun reminderDuringSpringGapKeepsOriginalEventTime() {
    val zone = ZoneId.of("America/New_York")
    val event =
      CalendarEvent(
        date = LocalDate.of(2026, 3, 9),
        start = LocalTime.of(2, 30),
        end = LocalTime.of(3, 30),
        reminder = Reminder.DAY,
      )

    val day = requireNotNull(event.nextReminderDate(Instant.parse("2026-03-01T00:00:00Z"), zone))

    assertEquals(LocalTime.of(3, 30), event.triggerOn(day, zone).atZone(zone).toLocalTime())
    assertEquals(event.date.atTime(2, 30), event.startOn(day))
  }
}
