package deltazero.amarok.filehider

import android.content.Context
import android.util.Log
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ShellUtils
import deltazero.amarok.R
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.Hider
import deltazero.amarok.utils.MediaStoreHelper
import deltazero.amarok.utils.await
import deltazero.amarok.utils.awaitShell
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

class ChmodFileHider(private val context: Context) : FileHider {
  override val mode = FileHiderMode.CHMOD
  override val name = "Chmod"

  override suspend fun activate(): ActivationResult {
    val shell = awaitShell()
    return if (shell.isRoot) {
      ActivationResult(success = true, msgResId = 0)
    } else {
      ActivationResult(success = false, msgResId = R.string.root_not_ava)
    }
  }

  override suspend fun process(targetDirs: Set<String>, action: Hider.Action): Set<String> {
    val perm = if (action == Hider.Action.HIDE) "0" else "2770"
    val shell = Shell.getShell()
    val completed = mutableSetOf<String>()
    for (dir in targetDirs) {
      coroutineContext.ensureActive()
      if (!dir.startsWith("/storage/emulated/")) {
        Log.w("ChmodFileHider", "Unsupported path: $dir")
        continue
      }
      val path = "/data/media/" + dir.removePrefix("/storage/emulated/")
      val result = shell.newJob().add("chmod -R $perm ${ShellUtils.escapedString(path)}").await()
      if (result.isSuccess) completed += dir
      else Log.w("ChmodFileHider", "chmod failed for $dir: ${result.code}")
    }
    if (completed.isNotEmpty()) MediaStoreHelper.scan(context, completed)
    return completed
  }
}
