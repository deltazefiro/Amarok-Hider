package deltazero.amarok.apphider

import com.topjohnwu.superuser.Shell
import deltazero.amarok.R
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.AppKey
import deltazero.amarok.core.Hider
import deltazero.amarok.utils.await
import deltazero.amarok.utils.awaitShell
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

class RootAppHider(private val options: AppHiderOptions) : AppHider {
  override val mode = AppHiderMode.ROOT
  override val name = "Root"

  override suspend fun activate(): ActivationResult {
    val shell = awaitShell()
    return if (shell.isRoot) {
      ActivationResult(success = true, msgResId = 0)
    } else {
      ActivationResult(success = false, msgResId = R.string.root_not_ava)
    }
  }

  override suspend fun process(pkgNames: Set<String>, action: Hider.Action) {
    for (raw in pkgNames) {
      coroutineContext.ensureActive()
      val key = AppKey.parse(raw)
      // Clone-profile packages (dual apps, work profile) live in their own Android user. They
      // only support enable/disable for the management user when acting as shell; `pm hide`
      // needs a higher privilege. Primary-user packages keep their original commands.
      if (key.userId != AppKey.PRIMARY_USER_ID) {
        val command =
          when (action) {
            Hider.Action.HIDE ->
              if (options.disableOnly) "pm disable-user --user ${key.userId} ${key.packageName}"
              else "pm disable --user ${key.userId} ${key.packageName}"
            Hider.Action.UNHIDE -> "pm enable --user ${key.userId} ${key.packageName}"
          }
        Shell.cmd(command).await()
        continue
      }
      when (action) {
        Hider.Action.HIDE -> {
          if (options.disableOnly) {
            Shell.cmd("pm disable ${key.packageName}").await()
          } else {
            Shell.cmd("pm disable ${key.packageName}; pm hide ${key.packageName}").await()
          }
        }
        Hider.Action.UNHIDE -> {
          Shell.cmd("pm unhide ${key.packageName}; pm enable ${key.packageName}").await()
        }
      }
    }
  }
}
