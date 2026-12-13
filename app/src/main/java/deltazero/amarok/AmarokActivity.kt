package deltazero.amarok

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.core.SettingsSnapshot
import deltazero.amarok.ui.CalendarActivity
import deltazero.amarok.ui.SecurityAuthActivity
import deltazero.amarok.utils.SecurityUtil
import javax.inject.Inject

@AndroidEntryPoint
open class AmarokActivity : AppCompatActivity() {
  @Inject lateinit var settingsRepo: SettingsRepository

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Enable edge-to-edge display
    enableEdgeToEdge()
  }

  override fun onStart() {
    applyWindowPrivacy(settingsRepo.settings.value)
    super.onStart()
  }

  override fun onResume() {
    super.onResume()
    when {
      SecurityUtil.isDisguiseNeeded(settingsRepo) ->
        startActivity(Intent(this, CalendarActivity::class.java))
      SecurityUtil.isUnlockRequired(settingsRepo) ->
        startActivity(Intent(this, SecurityAuthActivity::class.java))
      else -> onUnlockedResume()
    }
  }

  protected open fun onUnlockedResume() {}
}

internal fun Activity.applyWindowPrivacy(settings: SettingsSnapshot) {
  if (settings.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if (settings.hideFromRecents) {
    getSystemService(ActivityManager::class.java)
      .appTasks
      .firstOrNull { task ->
        val info = task.taskInfo ?: return@firstOrNull false
        val id =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId
          else @Suppress("DEPRECATION") info.id
        id == taskId
      }
      ?.setExcludeFromRecents(true)
  }
}
