package deltazero.amarok.receivers

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import dagger.hilt.android.EntryPointAccessors
import deltazero.amarok.AmarokApplication
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.ui.SecurityAuthForQSActivity
import deltazero.amarok.utils.SecurityUtil

class ActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    dispatch(context, intent.action, externalIntent = intent)
  }

  companion object {
    const val ACTION_HIDE = "deltazero.amarok.HIDE"
    const val ACTION_UNHIDE = "deltazero.amarok.UNHIDE"
    const val ACTION_TOGGLE = "deltazero.amarok.TOGGLE"

    const val EXTRA_API_KEY = "api_key"

    internal fun dispatch(context: Context, action: String?, externalIntent: Intent?) {
      if (action !in setOf(ACTION_HIDE, ACTION_UNHIDE, ACTION_TOGGLE)) {
        Log.w("ActionReceiver", "Invalid action: $action")
        val message = context.getString(R.string.invalid_action, action)
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        return
      }

      val external = externalIntent != null
      if (externalIntent != null) {
        val api = settingsRepo(context).settings.value.intentApi ?: return
        if (!api.accepts(externalIntent.getStringExtra(EXTRA_API_KEY))) return
      }

      val state = Hider.getState()
      if (state == Hider.State.PROCESSING) {
        Log.w("ActionReceiver", "Already processing. Ignore the new action.")
        return
      }

      val hide = action == ACTION_HIDE || (action == ACTION_TOGGLE && state == Hider.State.VISIBLE)
      if (hide) {
        Hider.processAll(context, Hider.Action.HIDE, external = external)
      } else if (SecurityUtil.isUnlockRequired(settingsRepo(context))) {
        SecurityAuthForQSActivity.start(context, external)
      } else {
        Hider.processAll(context, Hider.Action.UNHIDE, external = external)
      }
    }

    private fun settingsRepo(context: Context) =
      EntryPointAccessors.fromApplication(
          context.applicationContext,
          AmarokApplication.RepositoryEntryPoint::class.java,
        )
        .settingsRepository()
  }
}

class LocalActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    ActionReceiver.dispatch(context, intent.action, externalIntent = null)
  }

  companion object {
    fun pendingIntent(context: Context, action: String): PendingIntent =
      PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, LocalActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE,
      )
  }
}
