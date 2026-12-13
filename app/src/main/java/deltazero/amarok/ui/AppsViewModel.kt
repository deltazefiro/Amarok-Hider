package deltazero.amarok.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.withContext

@HiltViewModel
class AppsViewModel
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val hiderStateRepo: HiderStateRepository,
) : ViewModel() {
  private val appInfoUtil = AppInfoUtil(context, hiderStateRepo)

  private data class PackageSnapshot(val apps: List<AppInfo>, val managed: Set<String>)

  private val packages = MutableStateFlow<PackageSnapshot?>(null)

  val managedApps: StateFlow<List<AppInfo>?> =
    combine(packages, hiderStateRepo.managedApps) { snapshot, managed ->
        if (snapshot == null) return@combine null
        val matches = snapshot.apps.filter { it.packageName() in managed }
        // Show placeholders rather than an empty grid while resolving a new selection.
        if (matches.isEmpty() && !snapshot.managed.containsAll(managed)) null else matches
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val appStates = Hider.appStates

  suspend fun observeManagedApps() {
    hiderStateRepo.managedApps.collectLatest { managed ->
      val apps = withContext(Dispatchers.IO) { appInfoUtil.resolveManagedApps(managed) }
      packages.value = PackageSnapshot(apps, managed)
    }
  }

  fun hideApp(pkgName: String) {
    Hider.processApps(context, setOf(pkgName), Hider.Action.HIDE)
  }

  fun unhideApp(pkgName: String) {
    Hider.processApps(context, setOf(pkgName), Hider.Action.UNHIDE)
  }
}
