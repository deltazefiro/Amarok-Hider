package deltazero.amarok.ui

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.text.format.DateUtils
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import deltazero.amarok.R
import deltazero.amarok.apphider.AppHider
import deltazero.amarok.apphider.AppHiderMode
import deltazero.amarok.core.ActivityRepository
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.filehider.FileHider
import deltazero.amarok.filehider.FileHiderMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val hiderStateRepo: HiderStateRepository,
  private val settingsRepo: SettingsRepository,
  private val activityRepo: ActivityRepository,
) : ViewModel() {

  private val appHiderInfo: Flow<HiderInfo> =
    combine(settingsRepo.settings, Hider.appHiderError) { settings, error ->
      HiderInfo(
        name = AppHider.build(context, settings.appHiderMode).name,
        enabled = settings.appHiderMode != AppHiderMode.NONE,
        hasError = error != 0,
      )
    }

  private val fileHiderInfo: Flow<HiderInfo> =
    combine(settingsRepo.settings, Hider.fileHiderError) { settings, error ->
      HiderInfo(
        name = FileHider.build(context, settings.fileHiderMode, settings).name,
        enabled = settings.fileHiderMode != FileHiderMode.NONE,
        hasError = error != 0,
      )
    }

  private val appPreviews: Flow<List<PreviewItem>> =
    hiderStateRepo.managedApps
      .map { pkgs -> pkgs.sorted().take(MAX_PREVIEWS).map(::loadAppPreview) }
      .flowOn(Dispatchers.IO)

  private val folderPreviews: Flow<List<PreviewItem>> =
    hiderStateRepo.managedFolders.map { paths ->
      paths.sorted().take(MAX_PREVIEWS).map { PreviewItem.Folder(folderName(it)) }
    }

  private data class Counts(
    val apps: Int,
    val folders: Int,
    val hiddenApps: Int,
    val hiddenFolders: Int,
  )

  private data class HiderInfo(val name: String, val enabled: Boolean, val hasError: Boolean)

  private data class Core(
    val state: Hider.State,
    val counts: Counts,
    val appHider: HiderInfo,
    val fileHider: HiderInfo,
  )

  private data class Activity(
    val lastHiddenAt: Long?,
    val lastRevealedAt: Long?,
    val revealDays: Set<LocalDate>,
  )

  private val countsFlow: Flow<Counts> =
    combine(
      hiderStateRepo.managedApps,
      hiderStateRepo.managedFolders,
      hiderStateRepo.hiddenApps,
      hiderStateRepo.hiddenFolders,
    ) { managedApps, managedFolders, hiddenApps, hiddenFolders ->
      Counts(
        apps = managedApps.size,
        folders = managedFolders.size,
        hiddenApps = hiddenApps.size,
        hiddenFolders = hiddenFolders.size,
      )
    }

  private val coreFlow: Flow<Core> =
    combine(Hider.state, countsFlow, appHiderInfo, fileHiderInfo) {
      state,
      counts,
      appHider,
      fileHider ->
      Core(state = state, counts = counts, appHider = appHider, fileHider = fileHider)
    }

  private val activityFlow: Flow<Activity> =
    combine(activityRepo.lastHiddenAt, activityRepo.lastRevealedAt, activityRepo.revealDays) {
      lastHidden,
      lastRevealed,
      revealDays ->
      Activity(lastHidden, lastRevealed, revealDays)
    }

  private val previewsFlow: Flow<Pair<List<PreviewItem>, List<PreviewItem>>> =
    combine(appPreviews, folderPreviews) { apps, folders -> apps to folders }

  val uiState: StateFlow<DashboardUiState> =
    combine(coreFlow, activityFlow, previewsFlow) { core, activity, previews ->
        buildUiState(core, activity, previews)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

  private fun buildUiState(
    core: Core,
    activity: Activity,
    previews: Pair<List<PreviewItem>, List<PreviewItem>>,
  ): DashboardUiState {
    val today = LocalDate.now()

    val actionTs =
      if (core.state == Hider.State.HIDDEN) activity.lastHiddenAt else activity.lastRevealedAt
    val lastActionLabel = actionTs?.let(::relativeTime).orEmpty()

    val daysSinceReveal =
      activity.lastRevealedAt?.let { ChronoUnit.DAYS.between(toLocalDate(it), today).toInt() }
    val revealHeadline =
      when (daysSinceReveal) {
        null -> context.getString(R.string.dashboard_never_revealed)
        0 -> context.getString(R.string.dashboard_revealed_today)
        1 -> context.getString(R.string.dashboard_revealed_yesterday)
        else ->
          context.resources.getQuantityString(
            R.plurals.dashboard_last_revealed_days_ago,
            daysSinceReveal,
            daysSinceReveal,
          )
      }

    val revealsLast30 = activity.revealDays.count { it.isAfter(today.minusDays(30)) }

    return DashboardUiState(
      state = core.state,
      appCount = core.counts.apps,
      folderCount = core.counts.folders,
      hiddenAppCount = core.counts.hiddenApps,
      hiddenFolderCount = core.counts.hiddenFolders,
      appHiderName = core.appHider.name,
      fileHiderName = core.fileHider.name,
      appHiderEnabled = core.appHider.enabled,
      fileHiderEnabled = core.fileHider.enabled,
      appHiderError = core.appHider.hasError,
      fileHiderError = core.fileHider.hasError,
      appPreviews = previews.first,
      folderPreviews = previews.second,
      lastActionLabel = lastActionLabel,
      revealHeadline = revealHeadline,
      revealRateLabel = revealRateLabel(revealsLast30),
      revealDays = activity.revealDays,
      today = today,
    )
  }

  private fun loadAppPreview(pkgName: String): PreviewItem.App {
    val fallbackLabel = pkgName.substringAfterLast('.')
    val label =
      try {
        val pm = context.packageManager
        val info =
          pm.getApplicationInfo(
            pkgName,
            PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES,
          )
        pm.getApplicationLabel(info).toString()
      } catch (_: PackageManager.NameNotFoundException) {
        fallbackLabel
      } catch (_: Resources.NotFoundException) {
        fallbackLabel
      } catch (_: SecurityException) {
        fallbackLabel
      }
    return PreviewItem.App(packageName = pkgName, label = label)
  }

  private fun folderName(path: String): String =
    path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

  private fun relativeTime(timestamp: Long): String =
    DateUtils.getRelativeTimeSpanString(
        timestamp,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
      )
      .toString()

  private fun revealRateLabel(revealsLast30: Int): String {
    val perWeek = revealsLast30 * 7 / 30.0
    val rounded = (perWeek * 10).roundToInt() / 10.0
    val text =
      NumberFormat.getNumberInstance(context.resources.configuration.locales[0])
        .apply { maximumFractionDigits = 1 }
        .format(rounded)
    return context.resources.getQuantityString(
      R.plurals.dashboard_reveals_per_week,
      if (rounded == 1.0) 1 else 2,
      text,
    )
  }

  private fun toLocalDate(timestamp: Long): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

  private companion object {
    const val MAX_PREVIEWS = 3
  }
}
