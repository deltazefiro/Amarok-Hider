package deltazero.amarok.filehider

import android.content.Context
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.Hider
import deltazero.amarok.core.SettingsSnapshot

data class FileProgress(val action: Hider.Action?, val completed: Long, val total: Long) {
  val percent: Int
    get() = if (total == 0L) 0 else (completed * 100 / total).coerceIn(0, 100).toInt()
}

sealed interface FileHider {
  val mode: FileHiderMode
  val name: String

  suspend fun activate(): ActivationResult

  suspend fun process(targetDirs: Set<String>, action: Hider.Action)

  companion object {
    @JvmStatic
    fun build(
      context: Context,
      mode: FileHiderMode,
      settings: SettingsSnapshot,
      onProgress: (path: String, progress: FileProgress) -> Unit = { _, _ -> },
    ): FileHider =
      when (mode) {
        FileHiderMode.NONE -> NoneFileHider()
        FileHiderMode.OBFUSCATE -> ObfuscateFileHider(context, settings, onProgress)
        FileHiderMode.NOMEDIA -> NoMediaFileHider(context)
        FileHiderMode.CHMOD -> ChmodFileHider(context)
      }
  }
}
