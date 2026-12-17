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
import deltazero.amarok.core.AppKey
import deltazero.amarok.core.AppProfile
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.filehider.FileHider
import deltazero.amarok.filehider.FileHiderMode
import deltazero.amarok.filehider.FileProgress
import java.text.NumberFormat
import java.time.LocalDate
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
import kotlinx.coroutines.launch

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

  private data class HiderInfo(val name: String, val enabled: Boolean, val hasError: Boolean)

  private data class Core(
    val apps: VisibilityCounts,
    val folders: VisibilityCounts,
    val appHider: HiderInfo,
    val fileHider: HiderInfo,
  )

  private data class Activity(
    val lastHiddenAt: Long?,
    val lastRevealedAt: Long?,
    val revealDays: Set<LocalDate>,
  )

  private val coreFlow: Flow<Core> =
    combine(
      combine(hiderStateRepo.managedApps, hiderStateRepo.hiddenApps, ::VisibilityCounts),
      combine(hiderStateRepo.managedFolders, hiderStateRepo.hiddenFolders, ::VisibilityCounts),
      appHiderInfo,
      fileHiderInfo,
      ::Core,
    )

  private val activityFlow: Flow<Activity> =
    combine(activityRepo.lastHiddenAt, activityRepo.lastRevealedAt, activityRepo.revealDays) {
      lastHidden,
      lastRevealed,
      revealDays ->
      Activity(lastHidden, lastRevealed, revealDays)
    }

  private val previewsFlow: Flow<Pair<List<PreviewItem>, List<PreviewItem>>> =
    combine(appPreviews, folderPreviews) { apps, folders -> apps to folders }

  private val profileFlow: Flow<ProfileUiState> =
    combine(hiderStateRepo.profiles, hiderStateRepo.activeProfileId, hiderStateRepo.managedApps) {
      profiles,
      activeId,
      managed ->
      ProfileUiState(profiles, activeId, managed)
    }

  val profileState: StateFlow<ProfileUiState> =
    profileFlow.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileUiState())

  fun switchProfile(profile: AppProfile) {
    Hider.switchProfile(context, profile)
  }

  /** Creates an empty profile and immediately switches to it. */
  fun createProfileFromCurrent(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      val profile = hiderStateRepo.createEmptyProfile(trimmed)
      Hider.switchProfile(context, profile)
    }
  }

  val uiState: StateFlow<DashboardUiState> =
    combine(coreFlow, activityFlow, previewsFlow) { core, activity, previews ->
        buildUiState(core, activity, previews)
      }
      .combine(Hider.state) { state, hider ->
        state.copy(processing = hider == Hider.State.PROCESSING)
      }
      .combine(Hider.folderProgress) { state, folders ->
        state.copy(fileProgress = FileProgress.aggregate(folders.values))
      }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DashboardUiState(
          apps =
            VisibilityCounts(hiderStateRepo.managedApps.value, hiderStateRepo.hiddenApps.value),
          folders =
            VisibilityCounts(
              hiderStateRepo.managedFolders.value,
              hiderStateRepo.hiddenFolders.value,
            ),
        ),
      )

  private fun buildUiState(
    core: Core,
    activity: Activity,
    previews: Pair<List<PreviewItem>, List<PreviewItem>>,
  ): DashboardUiState {
    val today = LocalDate.now()

    val actionTs =
      when ((core.apps + core.folders).dashboardStatus) {
        DashboardStatus.HIDDEN -> activity.lastHiddenAt
        DashboardStatus.VISIBLE -> activity.lastRevealedAt
        DashboardStatus.PARTIALLY_HIDDEN ->
          listOfNotNull(activity.lastHiddenAt, activity.lastRevealedAt).maxOrNull()
      }
    val lastActionLabel = actionTs?.let(::relativeTime).orEmpty()

    val revealsLast30 = activity.revealDays.count { it.isAfter(today.minusDays(30)) }

    return DashboardUiState(
      apps = core.apps,
      folders = core.folders,
      appHiderName = core.appHider.name,
      fileHiderName = core.fileHider.name,
      appHiderEnabled = core.appHider.enabled,
      fileHiderEnabled = core.fileHider.enabled,
      appHiderError = core.appHider.hasError,
      fileHiderError = core.fileHider.hasError,
      appPreviews = previews.first,
      folderPreviews = previews.second,
      lastActionLabel = lastActionLabel,
      revealRateLabel = revealRateLabel(revealsLast30),
      revealDays = activity.revealDays,
      today = today,
    )
  }

  private fun loadAppPreview(key: String): PreviewItem.App {
    val parsed = AppKey.parse(key)
    val pkgName = parsed.packageName
    val fallbackLabel = pkgName.substringAfterLast('.')
    val label =
      try {
        val pm = context.packageManager
        // Clone-profile apps resolve through the primary-user package of the same name.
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
    return PreviewItem.App(packageName = pkgName, label = label, userId = parsed.userId)
  }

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

  private companion object {
    const val MAX_PREVIEWS = 3
  }
}
