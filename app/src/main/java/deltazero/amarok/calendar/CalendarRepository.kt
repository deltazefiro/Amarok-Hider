package deltazero.amarok.calendar

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// The occurrence date survives late alarms and local times skipped by daylight saving.
private data class Entry(val event: CalendarEvent, val reminderDate: LocalDate?) {
  fun trigger(zone: ZoneId) = reminderDate?.let { event.triggerOn(it, zone) }
}

@Singleton
class CalendarRepository @Inject constructor(@ApplicationContext context: Context) {
  private val store =
    DataStoreFactory.create(CalendarSerializer) {
      context.noBackupFilesDir.resolve("calendar.json")
    }
  private val reminders = CalendarReminders(context)
  private val lock = Mutex()
  val events = store.data.map { entries -> entries.map { it.event } }

  suspend fun save(event: CalendarEvent) = change(event.id, event)

  suspend fun delete(event: CalendarEvent) = change(event.id, null)

  private suspend fun change(id: String, replacement: CalendarEvent?) =
    lock.withLock {
      val entries =
        store.updateData { current ->
          val others = current.filterNot { it.event.id == id }
          if (replacement == null) others
          else
            others +
              Entry(
                replacement,
                replacement.nextReminderDate(Instant.now(), ZoneId.systemDefault()),
              )
        }
      reminders.dismiss(id)
      schedule(entries)
    }

  suspend fun refresh(clockChanged: Boolean = false) =
    lock.withLock {
      val now = Instant.now()
      val zone = ZoneId.systemDefault()
      val cutoff = now.minus(Duration.ofDays(1))
      val due = mutableMapOf<CalendarEvent, LocalDate>()
      val entries =
        store.updateData { current ->
          current.map { entry ->
            val event = entry.event
            val trigger = entry.trigger(zone)
            if (trigger == null || trigger > now) {
              return@map if (clockChanged) Entry(event, event.nextReminderDate(now, zone))
              else entry
            }

            // After extended downtime, skip stale occurrences but keep the latest recent one.
            var day =
              if (trigger > cutoff) entry.reminderDate else event.nextReminderDate(cutoff, zone)
            while (day != null) {
              val at = event.triggerOn(day, zone)
              if (at > now) break
              due[event] = day
              day = event.nextReminderDate(at, zone)
            }
            Entry(event, day)
          }
        }
      schedule(entries)
      for ((event, day) in due) reminders.show(event, event.startOn(day))
    }

  private fun schedule(entries: List<Entry>) {
    val zone = ZoneId.systemDefault()
    reminders.schedule(entries.mapNotNull { it.trigger(zone) }.minOrNull())
  }
}

private object CalendarSerializer : Serializer<List<Entry>> {
  override val defaultValue = emptyList<Entry>()

  override suspend fun readFrom(input: InputStream): List<Entry> {
    val array = JSONArray(input.bufferedReader().readText())
    return List(array.length()) { index ->
      val obj = array.getJSONObject(index)
      val event =
        CalendarEvent(
          id = obj.getString("id"),
          title = obj.getString("title"),
          date = LocalDate.parse(obj.getString("date")),
          start = if (obj.has("start")) LocalTime.parse(obj.getString("start")) else null,
          end = if (obj.has("end")) LocalTime.parse(obj.getString("end")) else null,
          repeat = Repeat.valueOf(obj.getString("repeat")),
          reminder = Reminder.valueOf(obj.getString("reminder")),
        )
      Entry(
        event,
        if (obj.has("reminderDate")) LocalDate.parse(obj.getString("reminderDate")) else null,
      )
    }
  }

  override suspend fun writeTo(t: List<Entry>, output: OutputStream) {
    val array = JSONArray()
    for ((event, reminderDate) in t) {
      array.put(
        JSONObject()
          .put("id", event.id)
          .put("title", event.title)
          .put("date", event.date.toString())
          .put("start", event.start?.toString())
          .put("end", event.end?.toString())
          .put("repeat", event.repeat.name)
          .put("reminder", event.reminder.name)
          .put("reminderDate", reminderDate?.toString())
      )
    }
    output.write(array.toString().toByteArray())
  }
}
