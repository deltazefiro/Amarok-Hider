package deltazero.amarok.utils

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import deltazero.amarok.AmarokApplication
import deltazero.amarok.core.Hider
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

/**
 * Auto hide on lock: once enabled, items are hidden after the device is locked (screen off), either
 * immediately or after [deltazero.amarok.core.SettingsSnapshot.autoHideDelay] minutes. If the
 * device is unlocked before the delay elapses, hiding is cancelled. Unlocking after hiding does not
 * reveal anything; the user has to reveal manually.
 */
class AutoHideUtil {

  class AutoHideWorker(context: Context, workerParams: WorkerParameters) :
    Worker(context, workerParams) {
    override fun doWork(): Result {
      val app = AmarokApplication.get() ?: return Result.success()
      if (Hider.getState() == Hider.State.HIDDEN) return Result.success()
      Log.i(TAG, "Auto hide triggered. Start hiding.")
      Hider.processAll(app, Hider.Action.HIDE, silent = true)
      return Result.success()
    }
  }

  companion object {
    private const val AUTO_HIDE_WORK_NAME = "deltazero.amarok.AUTO_HIDE_WORK"
    private const val TAG = "AutoHideUtil"

    /**
     * Schedules or starts hiding for the current lock session. Called when the screen turns off;
     * does nothing unless auto hide is enabled. A delay of 0 hides immediately.
     */
    @JvmStatic
    fun setAutoHide(context: Context) {
      val app = AmarokApplication.get() ?: return
      val settings = app.settingsRepo.settings.value
      if (!settings.autoHide || Hider.getState() == Hider.State.HIDDEN) return
      val delay = settings.autoHideDelay.coerceAtLeast(0)
      if (delay == 0) {
        Log.i(TAG, "Auto hide on lock: hiding immediately.")
        Hider.processAll(app, Hider.Action.HIDE, silent = true)
        return
      }
      Log.i(TAG, "Auto hide set. Delay: $delay minutes.")
      WorkManager.getInstance(context)
        .enqueueUniqueWork(
          AUTO_HIDE_WORK_NAME,
          ExistingWorkPolicy.REPLACE,
          OneTimeWorkRequest.Builder(AutoHideWorker::class.java)
            .setInitialDelay(delay.toLong(), TimeUnit.MINUTES)
            .build(),
        )
    }

    @JvmStatic
    fun cancelAutoHide(context: Context) {
      val workManager = WorkManager.getInstance(context)

      val future = workManager.getWorkInfosForUniqueWork(AUTO_HIDE_WORK_NAME)
      val workInfos: List<WorkInfo>
      try {
        workInfos = future.get()
      } catch (e: ExecutionException) {
        throw RuntimeException("Should not happen.", e)
      } catch (e: InterruptedException) {
        throw RuntimeException("Should not happen.", e)
      }

      if (workInfos.isEmpty()) return
      if (workInfos[0].state != WorkInfo.State.RUNNING) {
        workManager.cancelUniqueWork(AUTO_HIDE_WORK_NAME)
        Log.i(TAG, "Auto hide cancelled.")
      }
    }
  }
}
