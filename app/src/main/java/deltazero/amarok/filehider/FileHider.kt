package deltazero.amarok.filehider

import android.content.Context
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.Hider
import deltazero.amarok.core.SettingsSnapshot

data class FileProgress(val action: Hider.Action?, val completed: Long, val total: Long) {
  val percent: Int
    get() = if (total == 0L) 0 else (completed * 100 / total).coerceIn(0, 100).toInt()

  companion object {
    fun aggregate(folders: Collection<FileProgress>): FileProgress? {
      var action = folders.firstOrNull()?.action
      var completed = 0L
      var total = 0L
      for (folder in folders) {
        if (action != folder.action) action = null
        completed += folder.completed
        total += folder.total
      }
      return if (total == 0L) null else FileProgress(action, completed, total)
    }
  }
}

sealed interface FileHider {
  val mode: FileHiderMode
  val name: String

  suspend fun activate(): ActivationResult

  // Return the managed paths whose new state the controller should record.
  suspend fun process(targetDirs: Set<String>, action: Hider.Action): Set<String>

  companion object {
    @JvmStatic
    fun build(
      context: Context,
      mode: FileHiderMode,
      settings: SettingsSnapshot,
      onProgress: (Map<String, FileProgress>) -> Unit = {},
    ): FileHider =
      when (mode) {
        FileHiderMode.NONE -> NoneFileHider()
        FileHiderMode.OBFUSCATE -> ObfuscateFileHider(context, settings, onProgress)
        FileHiderMode.NOMEDIA -> NoMediaFileHider(context)
        FileHiderMode.CHMOD -> ChmodFileHider(context)
      }
  }
}
