package deltazero.amarok.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import deltazero.amarok.core.AppProfile
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import deltazero.amarok.utils.AppInfoUtil
import deltazero.amarok.utils.AppInfoUtil.AppInfo
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** View state of the app-profile switcher shared by the dashboard card and the Apps screen. */
data class ProfileUiState(
  val profiles: List<AppProfile> = emptyList(),
  val activeProfileId: String? = null,
  val managedApps: Set<String> = emptySet(),
) {
  val activeProfile: AppProfile?
    get() = profiles.find { it.id == activeProfileId }

  /** True when the managed list was edited since the active profile was saved. */
  val dirty: Boolean
    get() {
      val active = activeProfile ?: return false
      return active.apps != managedApps
    }
}

@HiltViewModel
class AppsViewModel
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val hiderStateRepo: HiderStateRepository,
) : ViewModel() {
  private val appInfoUtil = AppInfoUtil(context)

  private data class PackageSnapshot(val apps: List<AppInfo>, val managed: Set<String>)

  private val packages = MutableStateFlow<PackageSnapshot?>(null)

  val managedApps: StateFlow<List<AppInfo>?> =
    combine(packages, hiderStateRepo.managedApps) { snapshot, managed ->
        if (snapshot == null) return@combine null
        val matches = snapshot.apps.filter { it.key in managed }
        // Show placeholders rather than an empty grid while resolving a new selection.
        if (matches.isEmpty() && !snapshot.managed.containsAll(managed)) null else matches
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val appStates = Hider.appStates

  val profileState: StateFlow<ProfileUiState> =
    combine(hiderStateRepo.profiles, hiderStateRepo.activeProfileId, hiderStateRepo.managedApps) {
        profiles,
        activeId,
        managed ->
        ProfileUiState(profiles, activeId, managed)
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileUiState())

  suspend fun observeManagedApps() {
    hiderStateRepo.managedApps.collectLatest { managed ->
      val apps = withContext(Dispatchers.IO) { appInfoUtil.resolveManagedApps(managed) }
      packages.value = PackageSnapshot(apps, managed)
    }
  }

  fun hideApp(key: String) {
    Hider.processApps(context, setOf(key), Hider.Action.HIDE)
  }

  fun unhideApp(key: String) {
    Hider.processApps(context, setOf(key), Hider.Action.UNHIDE)
  }

  /** Switches to [profile]; hides/reveals the difference when apps are currently hidden. */
  fun switchProfile(profile: AppProfile) {
    Hider.switchProfile(context, profile)
  }

  /** Creates a profile holding the current managed list, then activates it. */
  /** Creates an empty profile and immediately switches to it. */
  fun createProfileFromCurrent(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      val profile = hiderStateRepo.createEmptyProfile(trimmed)
      Hider.switchProfile(context, profile)
    }
  }

  /** Renames [profile]; if it is the active one its app list is also refreshed from managed. */
  fun renameProfile(profile: AppProfile, name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      val active = hiderStateRepo.activeProfileId.value == profile.id
      val updated =
        if (active) profile.copy(name = trimmed, apps = hiderStateRepo.managedApps.value)
        else profile.copy(name = trimmed)
      hiderStateRepo.saveProfile(updated)
    }
  }

  fun deleteProfile(profile: AppProfile) {
    viewModelScope.launch { hiderStateRepo.deleteProfile(profile.id) }
  }

  /** Creates a copy of [profile] (same apps, new id) and switches to it. */
  fun cloneProfile(profile: AppProfile) {
    viewModelScope.launch {
      val sourceApps =
        if (hiderStateRepo.activeProfileId.value == profile.id) hiderStateRepo.managedApps.value
        else profile.apps
      val copy =
        hiderStateRepo.createProfile(AppProfile(name = "${profile.name} copy", apps = sourceApps))
      Hider.switchProfile(context, copy)
    }
  }

  /** Stores the current managed list into [profile] (saving picker edits to the active one). */
  fun saveProfileApps(profile: AppProfile) {
    viewModelScope.launch {
      hiderStateRepo.saveProfile(profile.copy(apps = hiderStateRepo.managedApps.value))
    }
  }
}
