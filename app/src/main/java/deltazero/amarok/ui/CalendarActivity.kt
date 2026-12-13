package deltazero.amarok.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.R
import deltazero.amarok.applyWindowPrivacy
import deltazero.amarok.calendar.CalendarReminders
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.ui.calendar.CalendarScreen
import deltazero.amarok.ui.calendar.CalendarViewModel
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.utils.SecurityUtil
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class CalendarActivity : AppCompatActivity() {
  @Inject lateinit var settingsRepo: SettingsRepository
  private val model: CalendarViewModel by viewModels()
  private var notificationsOff by mutableStateOf(false)
  private val requestNotifications =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) {
      notificationsOff = !it
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
      overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
    else @Suppress("DEPRECATION") overridePendingTransition(0, 0)

    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    onBackPressedDispatcher.addCallback(
      this,
      object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
          finishAffinity()
        }
      },
    )

    val initialDate =
      LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DAY, LocalDate.now().toEpochDay()))
    setContent {
      val settings by settingsRepo.settings.collectAsState()
      AmarokTheme(dynamicColor = settings.dynamicColor) {
        CalendarScreen(
          model = model,
          initialDate = initialDate,
          onReminder = ::checkNotifications,
          onDismissDisguise = {
            SecurityUtil.dismissDisguise()
            // A reminder can open the calendar without a MainActivity underneath.
            if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
            finish()
          },
        )
        var showInstruction by rememberSaveable {
          mutableStateOf(settings.doShowQuitDisguiseInstruct)
        }
        if (showInstruction) {
          AlertDialog(
            onDismissRequest = { showInstruction = false },
            title = { Text(stringResource(R.string.app_name_calendar)) },
            text = { Text(stringResource(R.string.close_disguise_spotlight_tip)) },
            confirmButton = {
              TextButton(onClick = { showInstruction = false }) {
                Text(stringResource(R.string.ok))
              }
            },
            dismissButton = {
              TextButton(
                onClick = {
                  showInstruction = false
                  lifecycleScope.launch { settingsRepo.setDoShowQuitDisguiseInstruct(false) }
                }
              ) {
                Text(stringResource(R.string.spotlight_do_not_show_again))
              }
            },
          )
        }
        if (notificationsOff) {
          AlertDialog(
            onDismissRequest = { notificationsOff = false },
            title = { Text(stringResource(R.string.calendar_reminders)) },
            text = { Text(stringResource(R.string.calendar_notifications_off)) },
            confirmButton = {
              TextButton(
                onClick = {
                  notificationsOff = false
                  startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                      .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                  )
                }
              ) {
                Text(stringResource(R.string.calendar_settings))
              }
            },
            dismissButton = {
              TextButton(onClick = { notificationsOff = false }) {
                Text(stringResource(R.string.cancel))
              }
            },
          )
        }
      }
    }
  }

  override fun onStart() {
    applyWindowPrivacy(settingsRepo.settings.value)
    super.onStart()
  }

  private fun checkNotifications() {
    if (
      Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      val manager = getSystemService(NotificationManager::class.java)
      notificationsOff =
        !manager.areNotificationsEnabled() ||
          manager.getNotificationChannel(CalendarReminders.CHANNEL)?.importance ==
            NotificationManager.IMPORTANCE_NONE
    }
  }

  companion object {
    const val EXTRA_DAY = "calendar_day"
  }
}
