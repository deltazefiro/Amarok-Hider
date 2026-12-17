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
    dispatch(context, intent, external = true)
  }

  companion object {
    const val ACTION_HIDE = "deltazero.amarok.HIDE"
    const val ACTION_UNHIDE = "deltazero.amarok.UNHIDE"
    const val ACTION_TOGGLE = "deltazero.amarok.TOGGLE"
    const val ACTION_SWITCH_PROFILE = "deltazero.amarok.SWITCH_PROFILE"

    const val EXTRA_API_KEY = "api_key"
    const val EXTRA_PROFILE = "profile"
    private val actions = setOf(ACTION_HIDE, ACTION_UNHIDE, ACTION_TOGGLE, ACTION_SWITCH_PROFILE)

    internal fun dispatch(
      context: Context,
      intent: Intent,
      external: Boolean,
      action: String? = intent.action,
    ) {
      if (action !in actions) {
        Log.w("ActionReceiver", "Invalid action: $action")
        val message = context.getString(R.string.invalid_action, action)
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        return
      }

      val repo = settingsRepo(context)
      if (
        external && !repo.settings.value.intentApi.accepts(intent.getStringExtra(EXTRA_API_KEY))
      ) {
        return
      }

      if (action == ACTION_SWITCH_PROFILE) {
        switchProfile(context, intent.getStringExtra(EXTRA_PROFILE), external)
        return
      }

      val state = Hider.getState()
      if (state == Hider.State.PROCESSING) {
        Log.w("ActionReceiver", "Already processing. Ignore the new action.")
        return
      }

      val hide = action == ACTION_HIDE || (action == ACTION_TOGGLE && state == Hider.State.VISIBLE)
      if (hide) {
        Hider.processAll(context, Hider.Action.HIDE, external = external)
      } else if (SecurityUtil.isUnlockRequired(repo)) {
        SecurityAuthForQSActivity.start(context, external)
      } else {
        Hider.processAll(context, Hider.Action.UNHIDE, external = external)
      }
    }

    private fun switchProfile(context: Context, target: String?, external: Boolean) {
      val entryPoint =
        EntryPointAccessors.fromApplication(
          context.applicationContext,
          AmarokApplication.RepositoryEntryPoint::class.java,
        )
      val profiles = entryPoint.hiderStateRepository().profiles.value
      val profile =
        profiles.find { it.id == target } ?: profiles.find { it.name.equals(target, true) }
      if (profile == null) {
        Log.w("ActionReceiver", "Profile not found: $target")
        Toast.makeText(
            context,
            context.getString(R.string.profile_not_found, target ?: ""),
            Toast.LENGTH_LONG,
          )
          .show()
        return
      }
      Hider.switchProfile(context, profile, external = external)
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
    ActionReceiver.dispatch(context, intent, external = false)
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
