package deltazero.amarok.ui.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import deltazero.amarok.apphider.AppHider
import deltazero.amarok.apphider.AppHiderMode
import deltazero.amarok.core.Hider
import deltazero.amarok.core.LockTrigger
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.core.SettingsSnapshot
import deltazero.amarok.core.ShellCommand
import deltazero.amarok.filehider.FileHider
import deltazero.amarok.filehider.FileHiderMode
import deltazero.amarok.utils.AppCenterUtil
import deltazero.amarok.utils.LauncherIconController
import deltazero.amarok.utils.SecurityUtil
import deltazero.amarok.utils.UpdateUtil
import deltazero.amarok.utils.XHideModuleBridge
import deltazero.amarok.utils.XHideStatus
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun packageVersionName(application: Context): String =
  try {
    application.packageManager.getPackageInfo(application.packageName, 0).versionName ?: "?"
  } catch (_: Exception) {
    "?"
  }

@HiltViewModel
class SettingsViewModel
@Inject
constructor(
  @param:ApplicationContext private val application: Context,
  private val settingsRepo: SettingsRepository,
) : ViewModel() {

  private val appVersionName = packageVersionName(application)

  private fun buildUiState(
    settings: SettingsSnapshot,
    appError: Int,
    fileError: Int,
    xHideStatus: XHideStatus,
  ) =
    SettingsUiState(
      workmode =
        WorkmodeSettingsState(
          appHiderMode = settings.appHiderMode,
          fileHiderMode = settings.fileHiderMode,
          appHiderName = AppHider.build(application, settings.appHiderMode).name,
          fileHiderName = FileHider.build(application, settings.fileHiderMode, settings).name,
          appHiderErrorResId = appError,
          fileHiderErrorResId = fileError,
          obfuscateLevel = settings.obfuscateLevel,
        ),
      xHide = XHideSettingsState(settings, xHideStatus),
      privacy = PrivacySettingsState(settings),
      quickHide = QuickHideSettingsState(settings),
      automation = AutomationSettingsState(settings),
      appearance = AppearanceSettingsState(settings),
      updates = UpdateSettingsState(settings, appVersionName),
    )

  val uiState: StateFlow<SettingsUiState> =
    combine(
        settingsRepo.settings,
        Hider.appHiderError,
        Hider.fileHiderError,
        XHideModuleBridge.status,
        ::buildUiState,
      )
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        buildUiState(
          settingsRepo.settings.value,
          Hider.appHiderError.value,
          Hider.fileHiderError.value,
          XHideModuleBridge.status.value,
        ),
      )

  private fun hasHiddenFiles(states: Map<String, Hider.State>) =
    states.values.any { it != Hider.State.VISIBLE }

  val hasHiddenFiles: StateFlow<Boolean> =
    Hider.folderStates
      .map(::hasHiddenFiles)
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        hasHiddenFiles(Hider.folderStates.value),
      )

  fun setAppHiderMode(mode: AppHiderMode) {
    viewModelScope.launch { Hider.switchAppHider(mode) }
  }

  fun setFileHiderMode(mode: FileHiderMode) {
    viewModelScope.launch { Hider.switchFileHider(mode) }
  }

  fun setObfuscateLevel(level: Int) =
    viewModelScope.launch { settingsRepo.setObfuscateLevel(level) }

  fun setXHideEnabled(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setXHideEnabled(enabled) }

  fun setDisableOnlyWithXHide(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setDisableOnlyWithXHide(enabled) }

  fun refreshXHideStatus() {
    XHideModuleBridge.refresh(application)
  }

  fun setPassword(hash: String?) {
    viewModelScope.launch {
      settingsRepo.setPassword(hash)
      if (hash != null) SecurityUtil.unlock()
    }
  }

  fun setBiometricAuth(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setBiometricAuth(enabled) }

  fun setLockTrigger(trigger: LockTrigger) =
    viewModelScope.launch { settingsRepo.setLockTrigger(trigger) }

  fun setDisguise(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setDisguise(enabled) }
    if (enabled) SecurityUtil.lockAndDisguise()
    LauncherIconController.setIconState(
      application,
      if (enabled) LauncherIconController.IconState.DISGUISED
      else LauncherIconController.IconState.VISIBLE,
    )
  }

  suspend fun isDialerVerified() = LauncherIconController.isDialerVerified(application)

  fun confirmHideIcon() {
    viewModelScope.launch {
      if (!isDialerVerified()) return@launch
      settingsRepo.setHideAmarokIcon(true)
      LauncherIconController.setIconState(application, LauncherIconController.IconState.HIDDEN)
    }
  }

  fun unhideIcon() {
    viewModelScope.launch { settingsRepo.setHideAmarokIcon(false) }
    LauncherIconController.setIconState(application, LauncherIconController.IconState.VISIBLE)
  }

  fun setHideFromRecents(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setHideFromRecents(enabled) }

  fun setBlockScreenshots(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setBlockScreenshots(enabled) }

  fun setDisableSecurityWhenUnhidden(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setDisableSecurityWhenUnhidden(enabled) }

  fun setDisableToasts(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setDisableToasts(enabled) }

  fun setQuickHideService(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepo.setQuickHideService(enabled)
      if (!enabled) settingsRepo.setPanicButton(false)
    }
  }

  fun setPanicButton(enabled: Boolean) {
    viewModelScope.launch {
      settingsRepo.setPanicButton(enabled)
      if (!enabled) settingsRepo.resetPanicButtonPosition()
    }
  }

  fun setPanicButtonColor(color: Int) =
    viewModelScope.launch { settingsRepo.setPanicButtonColor(color) }

  fun setAutoHide(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoHide(enabled) }

  fun setAutoHideDelay(delay: Float) =
    viewModelScope.launch { settingsRepo.setAutoHideDelay(delay.toInt()) }

  fun setIntentApiEnabled(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setIntentApiEnabled(enabled) }

  fun setIntentApiKeyRequired(required: Boolean) =
    viewModelScope.launch { settingsRepo.setIntentApiKeyRequired(required) }

  fun resetIntentApiKey() = viewModelScope.launch { settingsRepo.resetIntentApiKey() }

  fun saveShellCommand(command: ShellCommand) =
    viewModelScope.launch { settingsRepo.saveShellCommand(command) }

  fun deleteShellCommand(id: String) = viewModelScope.launch { settingsRepo.deleteShellCommand(id) }

  fun setDynamicColor(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }

  fun setDarkTheme(mode: Int) {
    AppCompatDelegate.setDefaultNightMode(mode)
    viewModelScope.launch { settingsRepo.setDarkTheme(mode) }
  }

  fun setInvertTileColor(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setInvertTileColor(enabled) }

  fun setUpdateChannel(channel: UpdateUtil.UpdateChannel) =
    viewModelScope.launch { settingsRepo.setUpdateChannel(channel) }

  fun setAutoUpdate(enabled: Boolean) =
    viewModelScope.launch { settingsRepo.setAutoUpdate(enabled) }

  fun setAnalyticsEnabled(enabled: Boolean) {
    AppCenterUtil.setAnalyticsEnabled(enabled)
  }

  fun forceUnhide() {
    Hider.forceUnhide(application)
  }
}
