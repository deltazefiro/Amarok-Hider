package deltazero.amarok.calendar

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.R
import deltazero.amarok.ui.CalendarActivity
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Date
import java.util.TimeZone
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class CalendarReminderReceiver : BroadcastReceiver() {
  @Inject lateinit var repository: CalendarRepository

  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        repository.refresh(
          intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        )
      } catch (e: IOException) {
        Log.e("Calendar", "Cannot refresh reminders", e)
      } finally {
        pending.finish()
      }
    }
  }
}

internal class CalendarReminders(private val context: Context) {
  private val alarms = context.getSystemService(AlarmManager::class.java)
  private val notifications = context.getSystemService(NotificationManager::class.java)

  fun schedule(next: Instant?) {
    val alarm =
      PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, CalendarReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE,
      )
    if (next == null) alarms.cancel(alarm)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarm)
  }

  fun dismiss(id: String) = notifications.cancel(id, 0)

  fun show(event: CalendarEvent, occurrence: LocalDateTime) {
    if (
      Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    )
      return
    notifications.createNotificationChannel(
      NotificationChannel(
        CHANNEL,
        context.getString(R.string.calendar_reminders),
        NotificationManager.IMPORTANCE_DEFAULT,
      )
    )
    val date = Date.from(occurrence.toInstant(ZoneOffset.UTC))
    val utc = TimeZone.getTimeZone("UTC")
    val day = DateFormat.getMediumDateFormat(context).apply { timeZone = utc }.format(date)
    val time =
      if (event.start == null) context.getString(R.string.calendar_all_day)
      else DateFormat.getTimeFormat(context).apply { timeZone = utc }.format(date)
    val open =
      Intent(context, CalendarActivity::class.java)
        .setAction(event.id)
        .putExtra(CalendarActivity.EXTRA_DAY, occurrence.toLocalDate().toEpochDay())
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val notification =
      NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_calendar_reminder)
        .setContentTitle(event.title)
        .setContentText("$day · $time")
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setLocalOnly(true)
        .setAutoCancel(true)
        .setContentIntent(
          PendingIntent.getActivity(
            context,
            0,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
          )
        )
        .build()
    notifications.notify(event.id, 0, notification)
  }

  companion object {
    const val CHANNEL = "calendar_reminders"
  }
}
