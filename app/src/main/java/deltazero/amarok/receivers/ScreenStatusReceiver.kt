package deltazero.amarok.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import deltazero.amarok.AmarokApplication
import deltazero.amarok.core.Hider
import deltazero.amarok.core.LockTrigger
import deltazero.amarok.utils.AutoHideUtil
import deltazero.amarok.utils.SecurityUtil

/**
 * Handles screen off and wake:
 * - [Intent.ACTION_SCREEN_OFF] locks the device: triggers the app lock/disguise and, if auto hide
 *   is enabled, hides items (immediately when the delay is 0, otherwise after the delay).
 * - [Intent.ACTION_USER_PRESENT] is sent when the user actually unlocks the device. Any pending
 *   delayed auto-hide is cancelled. If the delay elapsed while the device was still locked and the
 *   items were hidden, they stay hidden until revealed manually.
 */
class ScreenStatusReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val app = AmarokApplication.get() ?: return
    when (intent.action) {
      Intent.ACTION_USER_PRESENT -> {
        Log.i(TAG, "Device unlocked.")
        AutoHideUtil.cancelAutoHide(context)
        if (Hider.getState() == Hider.State.HIDDEN) {
          Log.i(TAG, "Items are hidden; waiting for manual reveal.")
        }
      }
      Intent.ACTION_SCREEN_OFF -> {
        Log.i(TAG, "Screen off (device locked).")
        SecurityUtil.onTrigger(LockTrigger.SCREEN_OFF, app.settingsRepo)
        AutoHideUtil.setAutoHide(context)
      }
    }
  }

  companion object {
    private const val TAG = "ScreenStatusReceiver"
  }
}
