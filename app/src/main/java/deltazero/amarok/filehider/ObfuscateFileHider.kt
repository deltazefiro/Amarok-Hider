package deltazero.amarok.filehider

import android.content.Context
import android.util.Base64
import android.util.Log
import deltazero.amarok.core.ActivationResult
import deltazero.amarok.core.Hider
import deltazero.amarok.core.SettingsSnapshot
import deltazero.amarok.utils.FileHiderUtil
import deltazero.amarok.utils.MediaStoreHelper
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

class ObfuscateFileHider(
  private val context: Context,
  settings: SettingsSnapshot,
  private val onProgress: (String, FileProgress) -> Unit,
) : FileHider {
  override val mode = FileHiderMode.OBFUSCATE
  override val name = "Obfuscate"

  private val processHeader: Boolean = settings.obfuscateFileHeader
  private val processTextFile: Boolean = settings.obfuscateTextFile
  private val processTextFileEnhanced: Boolean = settings.obfuscateTextFileEnhanced

  override suspend fun activate() = ActivationResult(success = true, msgResId = 0)

  override suspend fun process(targetDirs: Set<String>, action: Hider.Action) {
    val hide = action == Hider.Action.HIDE
    val totals = targetDirs.associateWith { countFiles(Paths.get(it), hide) }
    totals.forEach { (dir, total) -> onProgress(dir, FileProgress(action, 0, total)) }
    for ((dir, total) in totals) {
      try {
        processTree(dir, action, total)
        onProgress(dir, FileProgress(action, total, total))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Failed to process $dir: ", e)
      }
    }
    MediaStoreHelper.scan(context, targetDirs)
  }

  private suspend fun processTree(dir: String, action: Hider.Action, total: Long) {
    val hide = action == Hider.Action.HIDE
    val targetDir = Paths.get(dir)
    Log.i(TAG, "Start to process file tree: $targetDir")
    var processed = 0L
    var lastPercent = 0

    walkFiles(targetDir, hide, onDirectory = { processFilename(it, hide, FILENAME_NO_PROCESS_MARK) }) {
      path ->
      processFile(path, hide)
      if (total > 0) {
        processed++
        val percent = (processed * 100 / total).toInt()
        if (percent != lastPercent && percent < 100) {
          lastPercent = percent
          onProgress(dir, FileProgress(action, processed, total))
        }
      }
    }
  }

  private suspend fun countFiles(targetDir: Path, hide: Boolean): Long {
    var count = 0L
    try {
      walkFiles(targetDir, hide) { count++ }
    } catch (e: IOException) {
      Log.w(TAG, "Unable to estimate file count: $targetDir", e)
      return 0L
    }
    return count
  }

  private suspend fun walkFiles(
    root: Path,
    hide: Boolean,
    onDirectory: ((Path) -> Unit)? = null,
    onFile: (Path) -> Unit,
  ) {
    val jobContext = coroutineContext
    Files.walkFileTree(
      root,
      object : SimpleFileVisitor<Path>() {
        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
          jobContext.ensureActive()
          return FileVisitResult.CONTINUE
        }

        override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
          jobContext.ensureActive()
          val name = path.fileName.toString()
          if (name != ".nomedia" && FileHiderUtil.checkIsMarkInFilename(name) != hide) onFile(path)
          return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, e: IOException?): FileVisitResult {
          if (onDirectory == null) return super.postVisitDirectory(dir, e)
          jobContext.ensureActive()
          if (dir != root) onDirectory(dir)
          return FileVisitResult.CONTINUE
        }
      },
    )
    jobContext.ensureActive()
  }

  private fun processFile(path: Path, hide: Boolean) {
    val shouldProcessHeader = checkShouldProcessHeader(path, hide)
    val shouldProcessWhole = checkShouldProcessWhole(path, hide)
    val endingMark =
      when {
        shouldProcessWhole -> FILENAME_FULL_PROCESS_MARK
        shouldProcessHeader -> FILENAME_HEADER_PROCESS_MARK
        else -> FILENAME_NO_PROCESS_MARK
      }

    val newPath = processFilename(path, hide, endingMark) ?: return
    when {
      shouldProcessWhole -> processWholeFile(newPath)
      shouldProcessHeader -> processFileHeader(newPath)
    }
  }

  private fun processFilename(path: Path, hide: Boolean, extraEndingMark: String): Path? {
    val filename = path.fileName.toString()
    val hasEncoded = FileHiderUtil.checkIsMarkInFilename(filename)

    val newFilename: String =
      if (hide) {
        if (hasEncoded) {
          Log.d(TAG, "Found encoded name: $filename, skip...")
          return null
        }
        "." +
          Base64.encodeToString(filename.toByteArray(Charsets.UTF_8), BASE64_TAG) +
          extraEndingMark
      } else {
        if (!hasEncoded) {
          Log.w(TAG, "Found not coded name: $filename, skip...")
          return null
        }
        try {
          String(
            Base64.decode(FileHiderUtil.stripFilenameExtras(filename), BASE64_TAG),
            Charsets.UTF_8,
          )
        } catch (e: IllegalArgumentException) {
          Log.w(TAG, "Unable to decode: $filename")
          return null
        }
      }

    if (hide) Log.d(TAG, "Encode: $path -> $newFilename")
    else Log.d(TAG, "Decode: $path -> $newFilename")

    val newPath = Paths.get(path.parent.toString(), newFilename)
    val succeeded = path.toFile().renameTo(newPath.toFile())
    return if (succeeded) {
      newPath
    } else {
      Log.w(TAG, "Error when renaming file: $path -> $newPath")
      null
    }
  }

  private fun processFileHeader(path: Path) {
    Log.d(TAG, "Processing file header: $path")
    try {
      val file = path.toFile()
      val lastModified = file.lastModified()
      try {
        RandomAccessFile(file, "rw").use { raf ->
          val bytes = ByteArray(8)
          val numBytesRead = raf.read(bytes)
          val numBytesToReplace = maxOf(minOf(numBytesRead, 8), 0)
          for (i in 0 until numBytesToReplace) {
            bytes[i] = bytes[i].toInt().inv().toByte()
          }
          raf.seek(0)
          raf.write(bytes, 0, numBytesToReplace)
        }
      } catch (e: IOException) {
        Log.w(TAG, "processFileHeader failed: ", e)
      }
      file.setLastModified(lastModified)
    } catch (e: SecurityException) {
      Log.w(TAG, "processFileHeader failed: ", e)
    }
  }

  private fun processWholeFile(path: Path) {
    Log.d(TAG, "Processing whole file: $path")
    val buffer = ByteArray(1024)
    var numReadLoops = 0L
    try {
      val file = path.toFile()
      val lastModified = file.lastModified()
      try {
        RandomAccessFile(file, "rw").use { raf ->
          var numBytesRead: Int
          while (raf.read(buffer).also { numBytesRead = it } != -1) {
            val numBytesToReplace = maxOf(minOf(numBytesRead, buffer.size), 0)
            for (i in 0 until numBytesToReplace) {
              buffer[i] = buffer[i].toInt().inv().toByte()
            }
            raf.seek(numReadLoops * buffer.size)
            raf.write(buffer, 0, numBytesToReplace)
            numReadLoops++
          }
        }
      } catch (e: IOException) {
        Log.w(TAG, "processWholeFile failed: ", e)
      }
      file.setLastModified(lastModified)
    } catch (e: SecurityException) {
      Log.w(TAG, "processWholeFile failed: ", e)
    }
  }

  private fun checkShouldProcessWhole(path: Path, hide: Boolean): Boolean {
    if (!processHeader || !processTextFile) return false
    val filename = path.fileName.toString()
    return if (hide) {
      if (processTextFileEnhanced) {
        FileHiderUtil.checkIsTextFileEnhanced(path) &&
          FileHiderUtil.getFileSizeKB(path) <= MAX_PROCESS_WHOLE_FILE_SIZE_KB
      } else {
        FileHiderUtil.checkIsTextFile(filename) &&
          FileHiderUtil.getFileSizeKB(path) <= MAX_PROCESS_ENHANCED_WHOLE_FILE_SIZE_KB
      }
    } else {
      filename.endsWith(FILENAME_FULL_PROCESS_MARK)
    }
  }

  private fun checkShouldProcessHeader(path: Path, hide: Boolean): Boolean {
    val filename = path.fileName.toString()
    return if (hide) processHeader else filename.endsWith(FILENAME_HEADER_PROCESS_MARK)
  }

  companion object {
    private const val TAG = "FileHider"
    private const val MAX_PROCESS_WHOLE_FILE_SIZE_KB = 10 * 1024
    private const val MAX_PROCESS_ENHANCED_WHOLE_FILE_SIZE_KB = 30 * 1024
    private const val BASE64_TAG = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    const val FILENAME_NO_PROCESS_MARK = "!amk"
    const val FILENAME_FULL_PROCESS_MARK = "!amk1"
    const val FILENAME_HEADER_PROCESS_MARK = "!amk2"
  }
}
