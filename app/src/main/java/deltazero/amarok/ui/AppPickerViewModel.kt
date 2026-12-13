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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppPickerUiState(
  val apps: List<AppInfo> = emptyList(),
  val appStates: Map<String, Hider.State> = emptyMap(),
  val isLoading: Boolean = false,
  val searchQuery: String = "",
  val showSystemApps: Boolean = false,
  val showRootApps: Boolean = false,
  val pendingWarning: WarningType? = null,
)

enum class WarningType {
  SYSTEM_APPS,
  ROOT_APPS,
}

@HiltViewModel
class AppPickerViewModel
@Inject
constructor(
  @ApplicationContext context: Context,
  private val hiderStateRepo: HiderStateRepository,
) : ViewModel() {
  private val appInfoUtil = AppInfoUtil(context)

  private val _isLoading = MutableStateFlow(false)
  private val _searchQuery = MutableStateFlow("")
  private val _showSystemApps = MutableStateFlow(false)
  private val _showRootApps = MutableStateFlow(false)
  private val _pendingWarning = MutableStateFlow<WarningType?>(null)

  private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())

  private val filteredApps =
    combine(_allApps, hiderStateRepo.managedApps, _searchQuery, _showSystemApps, _showRootApps) {
      apps,
      managed,
      query,
      showSystem,
      showRoot ->
      AppPickerUiState(
        apps =
          apps.filter { app ->
            app.matches(query) &&
              (app.packageName() in managed ||
                ((showSystem || !app.isSystemApp) && (showRoot || !app.isRootApp)))
          },
        searchQuery = query,
        showSystemApps = showSystem,
        showRootApps = showRoot,
      )
    }

  val uiState: StateFlow<AppPickerUiState> =
    combine(filteredApps, Hider.appStates, _isLoading, _pendingWarning) {
        state,
        appStates,
        loading,
        warning ->
        state.copy(appStates = appStates, isLoading = loading, pendingWarning = warning)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPickerUiState())

  init {
    refreshApps()
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun requestToggleSystemApps() {
    if (_showSystemApps.value) {
      _showSystemApps.value = false
    } else {
      _pendingWarning.value = WarningType.SYSTEM_APPS
    }
  }

  fun requestToggleRootApps() {
    if (_showRootApps.value) {
      _showRootApps.value = false
    } else {
      _pendingWarning.value = WarningType.ROOT_APPS
    }
  }

  fun confirmWarning() {
    when (_pendingWarning.value) {
      WarningType.SYSTEM_APPS -> _showSystemApps.value = true
      WarningType.ROOT_APPS -> _showRootApps.value = true
      null -> {}
    }
    _pendingWarning.value = null
  }

  fun dismissWarning() {
    _pendingWarning.value = null
  }

  fun toggleManagedApp(app: AppInfo) {
    val pkgName = app.packageName()
    when (Hider.appStates.value[pkgName]) {
      null -> viewModelScope.launch { hiderStateRepo.addManagedApp(pkgName) }
      Hider.State.VISIBLE -> Hider.removeManagedApp(pkgName)
      Hider.State.HIDDEN,
      Hider.State.PROCESSING -> Unit
    }
  }

  fun refreshApps() {
    if (!_isLoading.compareAndSet(false, true)) return
    viewModelScope.launch {
      try {
        _allApps.value =
          withContext(Dispatchers.IO) {
            appInfoUtil.loadInstalledApps(hiderStateRepo.managedApps.value)
          }
      } finally {
        _isLoading.value = false
      }
    }
  }
}
