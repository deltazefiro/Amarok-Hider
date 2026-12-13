package deltazero.amarok.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import dagger.hilt.android.qualifiers.ApplicationContext
import deltazero.amarok.R
import deltazero.amarok.apphider.AppHider
import deltazero.amarok.apphider.AppHiderMode
import deltazero.amarok.apphider.AppHiderOptions
import deltazero.amarok.core.HiderStateRepository.Target
import deltazero.amarok.filehider.FileHider
import deltazero.amarok.filehider.FileHiderMode
import deltazero.amarok.filehider.FileProgress
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Singleton
class HiderController
@Inject
constructor(
  @param:ApplicationContext private val applicationContext: Context,
  private val settingsRepo: SettingsRepository,
  private val hiderStateRepo: HiderStateRepository,
  private val activityRepo: ActivityRepository,
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val automation = CommandAutomation(settingsRepo, hiderStateRepo)
  private var commandVersion = 0L
  private val removingApps = mutableSetOf<String>()
  private val removingFolders = mutableSetOf<String>()
  private val apps = HiderOperations(scope)
  private val folders = HiderOperations(scope)
  val appActions = apps.actions
  val folderActions = folders.actions

  private lateinit var appHider: AppHider
  private lateinit var fileHider: FileHider

  private val _folderProgress = MutableStateFlow<Map<String, FileProgress>>(emptyMap())
  val folderProgress = _folderProgress.asStateFlow()
  private val _folderStates = MutableStateFlow<Map<String, Hider.State>>(emptyMap())
  private val _appStates = MutableStateFlow<Map<String, Hider.State>>(emptyMap())
  private val _state = MutableStateFlow(Hider.State.VISIBLE)
  private val _appHiderError = MutableStateFlow(0)
  private val _fileHiderError = MutableStateFlow(0)

  var initialized = false
    private set

  val state: StateFlow<Hider.State>
    get() = _state.asStateFlow()

  val folderStates: StateFlow<Map<String, Hider.State>>
    get() = _folderStates.asStateFlow()

  val appStates: StateFlow<Map<String, Hider.State>>
    get() = _appStates.asStateFlow()

  val appHiderError: StateFlow<Int>
    get() = _appHiderError.asStateFlow()

  val fileHiderError: StateFlow<Int>
    get() = _fileHiderError.asStateFlow()

  val stateLiveData: LiveData<Hider.State> by lazy { _state.asLiveData() }

  val appStatesLiveData: LiveData<Map<String, Hider.State>> by lazy { _appStates.asLiveData() }

  fun init(context: Context = applicationContext) {
    if (initialized) return
    val appContext = context.applicationContext
    buildStateFlows()
    val settings = settingsRepo.settings.value
    appHider = buildAppHider(appContext, settings.appHiderMode)
    fileHider = buildFileHider(appContext, settings.fileHiderMode)
    startConfigObservers(appContext)
    initialized = true
    scope.launch { activateAppHider(appContext, showToast = false) }
    scope.launch { activateFileHider(appContext, showToast = false) }
  }

  fun getState(): Hider.State = _state.value

  fun removeManagedApp(pkgName: String) {
    removeVisible(pkgName, appActions, removingApps, hiderStateRepo::removeManagedApp)
  }

  fun removeManagedFolder(path: String) {
    removeVisible(path, folderActions, removingFolders, hiderStateRepo::removeManagedFolder)
  }

  // Reserve on the same main dispatcher as target selection, before the DataStore edit suspends.
  private fun removeVisible(
    key: String,
    processing: StateFlow<Map<String, Hider.Action>>,
    removing: MutableSet<String>,
    remove: suspend (String) -> Unit,
  ) {
    scope.launch {
      if (key in processing.value || !removing.add(key)) return@launch
      try {
        remove(key)
      } finally {
        removing.remove(key)
      }
    }
  }

  fun processAll(
    context: Context,
    action: Hider.Action,
    target: Hider.Scope = Hider.Scope.ALL,
    external: Boolean = false,
  ) {
    process(context, action, target, external = external)
  }

  fun forceUnhide(context: Context) {
    process(context, Hider.Action.UNHIDE, Hider.Scope.ALL, force = true)
  }

  fun processApps(context: Context, pkgNames: Set<String>, action: Hider.Action) {
    process(context, action, Hider.Scope.APPS, pkgNames)
  }

  fun processFolders(context: Context, paths: Set<String>, action: Hider.Action) {
    process(context, action, Hider.Scope.FILES, paths)
  }

  private fun process(
    context: Context,
    action: Hider.Action,
    target: Hider.Scope,
    items: Set<String>? = null,
    force: Boolean = false,
    external: Boolean = false,
  ) {
    val appContext = context.applicationContext
    scope.launch {
      val version = ++commandVersion
      val managedApps = hiderStateRepo.managedApps.value - removingApps
      val managedFolders = hiderStateRepo.managedFolders.value - removingFolders
      val hide = action == Hider.Action.HIDE
      var changed = false

      // Only new batches invoke this callback. A bulk request can also join existing jobs.
      suspend fun persist(kind: Target, keys: Set<String>) {
        val count = hiderStateRepo.updateHidden(kind, keys, action)
        if (count > 0) {
          changed = true
          automation.itemsChanged(kind, action, count, external)
        }
        recordActivity(action)
      }

      automation.processingStarted()
      try {
        val appJobs =
          if (target == Hider.Scope.FILES) emptyList()
          else
            apps.start(
              managed = items?.intersect(managedApps) ?: managedApps,
              hidden = hiderStateRepo.hiddenApps.value,
              action = action,
              bulk = items == null,
              force = force,
            ) { keys ->
              val hider = appHider
              if (!activateAppHider(appContext, hider)) return@start false
              withContext(Dispatchers.IO) { hider.process(keys, action) }
              persist(Target.APP, keys)
              true
            }

        val folderJobs =
          if (target == Hider.Scope.APPS) emptyList()
          else
            folders.start(
              managed = items?.intersect(managedFolders) ?: managedFolders,
              hidden = hiderStateRepo.hiddenFolders.value,
              action = action,
              bulk = items == null,
              force = force,
            ) { keys ->
              try {
                val hider = fileHider
                if (!activateFileHider(appContext, hider)) return@start false
                withContext(Dispatchers.IO) { hider.process(keys, action) }
                persist(Target.FOLDER, keys)
                true
              } finally {
                _folderProgress.update { it - keys }
              }
            }

        // awaitAll fails fast on reversal, but the other scope may still commit changes.
        val jobs = appJobs + folderJobs
        jobs.joinAll()
        val succeeded = jobs.awaitAll().all { it }
        if (succeeded && changed) automation.actionFinished(action, external)

        // A finished scope can be reversed while the other scope is still running.
        if (
          target == Hider.Scope.ALL &&
            version == commandVersion &&
            succeeded &&
            !settingsRepo.settings.value.disableToasts
        ) {
          val msgRes =
            when {
              managedApps.isEmpty() && managedFolders.isEmpty() -> R.string.nothing_to_hide_toast
              hide -> R.string.hidden_toast
              else -> R.string.unhidden_toast
            }
          Toast.makeText(appContext, msgRes, Toast.LENGTH_SHORT).show()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to process $target: $action", e)
      } finally {
        automation.processingFinished()
      }
    }
  }

  private suspend fun recordActivity(action: Hider.Action) {
    when (action) {
      Hider.Action.HIDE -> activityRepo.recordHide()
      Hider.Action.UNHIDE -> activityRepo.recordReveal()
    }
  }

  suspend fun switchAppHider(mode: AppHiderMode) {
    settingsRepo.setAppHiderMode(mode)
  }

  suspend fun switchFileHider(mode: FileHiderMode) {
    settingsRepo.setFileHiderMode(mode)
  }

  private suspend fun activateAppHider(
    context: Context,
    hider: AppHider = appHider,
    showToast: Boolean = true,
  ): Boolean {
    val result = withContext(Dispatchers.IO) { hider.activate() }
    if (!result.success) {
      _appHiderError.value = result.msgResId
      if (showToast) showErrorToast(context, result.msgResId)
      return false
    }
    _appHiderError.value = 0
    return true
  }

  private suspend fun activateFileHider(
    context: Context,
    hider: FileHider = fileHider,
    showToast: Boolean = true,
  ): Boolean {
    val result = withContext(Dispatchers.IO) { hider.activate() }
    if (!result.success) {
      _fileHiderError.value = result.msgResId
      if (showToast) showErrorToast(context, result.msgResId)
      return false
    }
    _fileHiderError.value = 0
    return true
  }

  private fun buildStateFlows() {
    _folderStates.value =
      deriveStates(
        hiderStateRepo.managedFolders.value,
        hiderStateRepo.hiddenFolders.value,
        folderActions.value,
      )
    _appStates.value =
      deriveStates(
        hiderStateRepo.managedApps.value,
        hiderStateRepo.hiddenApps.value,
        appActions.value,
      )
    _state.value = computeState(_folderStates.value, _appStates.value)

    scope.launch {
      combine(hiderStateRepo.managedFolders, hiderStateRepo.hiddenFolders, folderActions) {
          managed,
          hidden,
          processing ->
          deriveStates(managed, hidden, processing)
        }
        .collect { _folderStates.value = it }
    }

    scope.launch {
      combine(hiderStateRepo.managedApps, hiderStateRepo.hiddenApps, appActions) {
          managed,
          hidden,
          processing ->
          deriveStates(managed, hidden, processing)
        }
        .collect { _appStates.value = it }
    }

    scope.launch {
      combine(_folderStates, _appStates) { folderStates, appStates ->
          computeState(folderStates, appStates)
        }
        .collect { _state.value = it }
    }
  }

  private fun startConfigObservers(context: Context) {
    scope.launch {
      var appliedConfig = AppHiderConfig.from(settingsRepo.settings.value)
      settingsRepo.settings
        .map { AppHiderConfig.from(it) }
        .distinctUntilChanged()
        .collect { config ->
          if (config == appliedConfig) return@collect
          appliedConfig = config
          val hider = buildAppHider(context, config.mode)
          appHider = hider
          activateAppHider(context, hider, showToast = false)
        }
    }

    scope.launch {
      var appliedConfig = FileHiderConfig.from(settingsRepo.settings.value)
      settingsRepo.settings
        .map { FileHiderConfig.from(it) }
        .distinctUntilChanged()
        .collect { config ->
          if (config == appliedConfig) return@collect
          appliedConfig = config
          val hider = buildFileHider(context, config.mode)
          fileHider = hider
          activateFileHider(context, hider, showToast = false)
        }
    }
  }

  private fun computeState(
    folderStates: Map<String, Hider.State>,
    appStates: Map<String, Hider.State>,
  ): Hider.State = computeStateForTest(folderStates, appStates)

  private fun deriveStates(
    managed: Set<String>,
    hidden: Set<String>,
    processing: Map<String, Hider.Action>,
  ): Map<String, Hider.State> =
    managed.associateWith { key ->
      when (key) {
        in processing -> Hider.State.PROCESSING
        in hidden -> Hider.State.HIDDEN
        else -> Hider.State.VISIBLE
      }
    }

  private fun reportFolderProgress(path: String, progress: FileProgress) {
    _folderProgress.update { it + (path to progress) }
  }

  private fun buildAppHider(context: Context, mode: AppHiderMode): AppHider {
    val settings = settingsRepo.settings.value
    return AppHider.build(
      context = context,
      mode = mode,
      options =
        AppHiderOptions(disableOnly = settings.xHideEnabled && settings.disableOnlyWithXHide),
    )
  }

  private fun buildFileHider(context: Context, mode: FileHiderMode): FileHider =
    FileHider.build(context, mode, settingsRepo.settings.value, ::reportFolderProgress)

  private data class AppHiderConfig(val mode: AppHiderMode, val disableOnly: Boolean) {
    companion object {
      fun from(settings: SettingsSnapshot) =
        AppHiderConfig(
          mode = settings.appHiderMode,
          disableOnly = settings.xHideEnabled && settings.disableOnlyWithXHide,
        )
    }
  }

  private data class FileHiderConfig(
    val mode: FileHiderMode,
    val obfuscateFileHeader: Boolean,
    val obfuscateTextFile: Boolean,
    val obfuscateTextFileEnhanced: Boolean,
  ) {
    companion object {
      fun from(settings: SettingsSnapshot) =
        FileHiderConfig(
          mode = settings.fileHiderMode,
          obfuscateFileHeader = settings.obfuscateFileHeader,
          obfuscateTextFile = settings.obfuscateTextFile,
          obfuscateTextFileEnhanced = settings.obfuscateTextFileEnhanced,
        )
    }
  }

  private fun showErrorToast(context: Context, msgResId: Int) {
    Handler(Looper.getMainLooper()).post {
      Toast.makeText(context, msgResId, Toast.LENGTH_LONG).show()
    }
  }

  companion object {
    private const val TAG = "Hider"

    internal fun computeStateForTest(
      folderStates: Map<String, Hider.State>,
      appStates: Map<String, Hider.State>,
    ): Hider.State {
      if (
        folderStates.any { it.value == Hider.State.PROCESSING } ||
          appStates.any { it.value == Hider.State.PROCESSING }
      ) {
        return Hider.State.PROCESSING
      }

      val anyHidden =
        appStates.any { it.value == Hider.State.HIDDEN } ||
          folderStates.any { it.value == Hider.State.HIDDEN }
      if (!anyHidden) return Hider.State.VISIBLE

      val allAppsHidden = appStates.all { it.value == Hider.State.HIDDEN }
      val allFoldersHidden = folderStates.all { it.value == Hider.State.HIDDEN }

      return if (allAppsHidden && allFoldersHidden) Hider.State.HIDDEN else Hider.State.VISIBLE
    }
  }
}
