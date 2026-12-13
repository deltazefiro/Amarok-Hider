package deltazero.amarok.utils

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import deltazero.amarok.BuildConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LauncherIconController {
  private const val LAUNCHER_DEFAULT = "deltazero.amarok.launcher.default"
  private const val LAUNCHER_CALENDAR = "deltazero.amarok.launcher.calendar"

  enum class IconState {
    VISIBLE, // Normal Amarok icon visible
    DISGUISED, // Calendar icon visible (disguised)
    HIDDEN, // No icon visible
  }

  // A restored backup must not vouch for a different phone or ROM.
  private fun verificationFile(context: Context) = File(context.noBackupFilesDir, "dialer-verified")

  suspend fun isDialerVerified(context: Context): Boolean =
    withContext(Dispatchers.IO) { verificationFile(context).isFile }

  suspend fun recordDialerLaunch(context: Context): Boolean =
    withContext(Dispatchers.IO) {
      try {
        verificationFile(context).createNewFile()
      } catch (_: IOException) {
        false
      }
    }

  @JvmStatic
  fun setIconState(activity: Activity, state: IconState) {
    val pm = activity.packageManager

    when (state) {
      IconState.VISIBLE -> {
        // Show normal Amarok icon
        setComponentState(pm, LAUNCHER_DEFAULT, true)
        setComponentState(pm, LAUNCHER_CALENDAR, false)
      }
      IconState.DISGUISED -> {
        // Show calendar icon (disguised)
        setComponentState(pm, LAUNCHER_CALENDAR, true)
        setComponentState(pm, LAUNCHER_DEFAULT, false)
      }
      IconState.HIDDEN -> {
        // Hide all icons
        setComponentState(pm, LAUNCHER_DEFAULT, false)
        setComponentState(pm, LAUNCHER_CALENDAR, false)
      }
    }
  }

  private fun setComponentState(pm: PackageManager, componentName: String, enabled: Boolean) {
    pm.setComponentEnabledSetting(
      ComponentName(BuildConfig.APPLICATION_ID, componentName),
      if (enabled) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
      } else {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
      },
      PackageManager.DONT_KILL_APP,
    )
  }
}
