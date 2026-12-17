package deltazero.amarok.core

import android.util.Log
import deltazero.amarok.core.HiderStateRepository.Target
import deltazero.amarok.core.HiderStateRepository.Visibility
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

internal class CommandAutomation(
  private val settingsRepo: SettingsRepository,
  private val hiderStateRepo: HiderStateRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val shellDispatcher = Dispatchers.IO.limitedParallelism(4)

  // Overlapping actions share one transition. Start the read immediately without suspending
  // the controller between reserving apps and folders.
  private var activeRequests = 0
  private lateinit var initial: Deferred<Visibility>
  private var changed = false
  private var includesExternal = false

  fun processingStarted() {
    if (activeRequests++ == 0) initial = scope.async { hiderStateRepo.visibility() }
  }

  fun itemsChanged(target: Target, action: Hider.Action, count: Int, external: Boolean) {
    changed = true
    includesExternal = includesExternal || external

    val hide = action == Hider.Action.HIDE
    val trigger =
      when (target) {
        Target.APP -> if (hide) CommandTrigger.APP_HIDDEN else CommandTrigger.APP_REVEALED
        Target.FOLDER -> if (hide) CommandTrigger.FOLDER_HIDDEN else CommandTrigger.FOLDER_REVEALED
      }
    dispatch(trigger, external, count)
  }

  fun actionFinished(action: Hider.Action, external: Boolean) {
    dispatch(
      when (action) {
        Hider.Action.HIDE -> CommandTrigger.HIDE_FINISHED
        Hider.Action.UNHIDE -> CommandTrigger.REVEAL_FINISHED
      },
      external,
    )
  }

  fun profileSwitched(profile: AppProfile, external: Boolean) {
    dispatch(CommandTrigger.PROFILE_SWITCHED, external)
  }

  fun processingFinished() {
    activeRequests--
    if (activeRequests != 0 || !changed) return
    val before = initial
    val external = includesExternal
    includesExternal = false
    changed = false
    scope.launch {
      try {
        val after = hiderStateRepo.visibility()
        if (after == before.await()) return@launch
        val trigger =
          when (after) {
            Visibility.HIDDEN -> CommandTrigger.HIDDEN
            Visibility.PARTIAL -> CommandTrigger.PARTIAL
            Visibility.VISIBLE -> CommandTrigger.VISIBLE
          }
        dispatch(trigger, external)
      } catch (_: IOException) {
        Log.w(TAG, "Could not read visibility for automation")
      }
    }
  }

  private fun dispatch(trigger: CommandTrigger, external: Boolean, count: Int = 1) {
    for (entry in settingsRepo.settings.value.shellCommands) {
      if (entry.trigger != trigger || (external && !entry.allowExternal)) continue
      repeat(count) { scope.launch(shellDispatcher) { execute(entry.command) } }
    }
  }

  private fun execute(command: String) {
    try {
      val devNull = File("/dev/null")
      val process =
        ProcessBuilder("/system/bin/sh", "-c", command)
          .redirectInput(devNull)
          .redirectOutput(devNull)
          .redirectError(devNull)
          .start()
      if (!process.waitFor(60, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        Log.w(TAG, "Automation command timed out")
      } else if (process.exitValue() != 0) {
        Log.w(TAG, "Automation command exited with status ${process.exitValue()}")
      }
    } catch (_: Exception) {
      Log.w(TAG, "Could not run automation command")
    }
  }

  private companion object {
    const val TAG = "CommandAutomation"
  }
}
