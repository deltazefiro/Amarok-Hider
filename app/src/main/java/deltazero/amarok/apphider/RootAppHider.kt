package deltazero.amarok.apphider

import com.topjohnwu.superuser.Shell
import deltazero.amarok.R
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.Hider
import deltazero.amarok.utils.await
import deltazero.amarok.utils.awaitShell
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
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
    if (pkgNames.isEmpty()) return
    if (options.disableOnly) {
      for (p in pkgNames) {
        coroutineContext.ensureActive()
        when (action) {
          Hider.Action.HIDE -> Shell.cmd("pm disable $p").await()
          Hider.Action.UNHIDE -> Shell.cmd("pm enable $p").await()
        }
      }
      return
    }

    // HyperOS 3's launcher deletes an app's icon (including its folder placement) from the
    // launcher database if `pm hide` arrives before it has processed `pm disable`, and restores
    // the app as a new shortcut in an empty cell on unhide. Disable the whole batch first, give
    // the launcher LAUNCHER_SETTLE_DELAY_MS to apply it, then hide the batch. Unhiding mirrors
    // the order: unhide the batch, wait, then enable. The delay is paid once per batch, not per
    // app, so hiding dozens of apps costs the same ~1.5 s.
    val packages = pkgNames.toList()
    when (action) {
      Hider.Action.HIDE -> {
        runAll(packages.map { "pm disable $it" })
        delay(LAUNCHER_SETTLE_DELAY_MS)
        runAll(packages.map { "pm hide $it" })
      }
      Hider.Action.UNHIDE -> {
        runAll(packages.map { "pm unhide $it" })
        delay(LAUNCHER_SETTLE_DELAY_MS)
        runAll(packages.map { "pm enable $it" })
      }
    }
  }

  private suspend fun runAll(commands: List<String>) {
    coroutineContext.ensureActive()
    Shell.cmd(commands.joinToString("; ")).await()
  }

  companion object {
    /**
     * Wait between the disable (or unhide) step and the hide (or enable) step so the launcher can
     * process the first state change before the package appears/disappears. Measured on HyperOS 3:
     * the launcher handles `pm disable` within ~30 ms; 1.5 s leaves ample margin.
     */
    internal const val LAUNCHER_SETTLE_DELAY_MS = 1_500L
  }
}
