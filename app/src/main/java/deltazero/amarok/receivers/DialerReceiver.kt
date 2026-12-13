package deltazero.amarok.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import deltazero.amarok.ui.MainActivity

class DialerReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val code = intent.data
    if (
      intent.action != "android.provider.Telephony.SECRET_CODE" ||
        code?.scheme != "android_secret_code" ||
        code.host != "262765"
    )
      return

    val startedAt = SystemClock.elapsedRealtime()
    val visible =
      ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    pendingLaunch = if (visible) null else startedAt
    context.startActivity(
      Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(EXTRA_LAUNCH_TIME, startedAt)
    )
  }

  companion object {
    private const val EXTRA_LAUNCH_TIME = "dialerLaunchTime"
    private var pendingLaunch: Long? = null

    // A blocked start may sit in the background task until the user opens it manually.
    fun consumeLaunch(intent: Intent): Boolean {
      val startedAt = pendingLaunch ?: return false
      pendingLaunch = null
      return intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 &&
        intent.getLongExtra(EXTRA_LAUNCH_TIME, -1) == startedAt &&
        SystemClock.elapsedRealtime() - startedAt < 5_000
    }
  }
}
