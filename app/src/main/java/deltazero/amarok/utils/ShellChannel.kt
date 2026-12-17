package deltazero.amarok.utils

import android.content.pm.PackageManager
import android.util.Log
import com.topjohnwu.superuser.Shell
import java.util.concurrent.TimeUnit
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

/**
 * Shell command channel for operations the app process itself is not allowed to perform
 * (clone-profile enumeration, starting another user's activity).
 *
 * When Shizuku is running and this app holds its permission, commands run with Shizuku's shell
 * identity (uid 2000, which has MANAGE_USERS / INTERACT_ACROSS_USERS). Otherwise the root shell
 * (libsu) is used when available.
 */
internal object ShellChannel {
  private const val TAG = "ShellChannel"

  data class CommandResult(val code: Int, val out: List<String>) {
    val isSuccess: Boolean
      get() = code == RESULT_OK
  }

  private const val RESULT_OK = 0

  private fun shizukuReady(): Boolean =
    runCatching {
        if (
          !Shizuku.isPreV11() &&
            Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        ) {
          true
        } else {
          false
        }
      }
      .getOrDefault(false)

  /**
   * Runs one shell line (`sh -c <command>`). Prefers Shizuku when its permission is granted so the
   * hider mode chosen by the user is honoured, and falls back to the root shell otherwise.
   */
  fun exec(command: String, timeoutSeconds: Long = 15): CommandResult {
    if (shizukuReady()) {
      runCatching { execShizuku(command, timeoutSeconds) }
        .onFailure { Log.w(TAG, "Shizuku exec failed, trying root: $command", it) }
        .getOrNull()
        ?.let {
          return it
        }
    }
    return execRoot(command)
  }

  private fun execShizuku(command: String, timeoutSeconds: Long): CommandResult {
    val process = newShizukuProcess(arrayOf("sh", "-c", command))
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
    if (!finished) {
      process.destroy()
      return CommandResult(-1, emptyList())
    }
    return CommandResult(
      process.exitValue(),
      output.lines().map { it.trim() }.filter { it.isNotEmpty() },
    )
  }

  @Suppress("UNCHECKED_CAST")
  private fun newShizukuProcess(cmd: Array<String>): ShizukuRemoteProcess {
    // Shizuku keeps its process helper private; calling it reflectively stays inside the app's
    // own library code, so no hidden-API restriction applies.
    val method =
      Shizuku::class
        .java
        .getDeclaredMethod(
          "newProcess",
          Array<String>::class.java,
          Array<String>::class.java,
          String::class.java,
        )
    method.isAccessible = true
    return method.invoke(null, cmd, null, null) as ShizukuRemoteProcess
  }

  private fun execRoot(command: String): CommandResult {
    val result = runCatching { Shell.cmd(command).exec() }.getOrNull()
    return if (result == null) {
      CommandResult(-1, emptyList())
    } else {
      CommandResult(result.code, result.out)
    }
  }
}
