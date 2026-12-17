package deltazero.amarok.core

import android.content.Context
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
  private val apps = HiderOperations(scope, hiderStateRepo.managedApps, hiderStateRepo.hiddenApps)
  private val folders =
    HiderOperations(scope, hiderStateRepo.managedFolders, hiderStateRepo.hiddenFolders)
  val appActions = apps.actions
  val folderActions = folders.actions

  private lateinit var appHider: AppHider
  private lateinit var fileHider: FileHider

  private val _folderProgress = MutableStateFlow<Map<String, FileProgress>>(emptyMap())
  val folderProgress =
    combine(_folderProgress, folderActions) { progress, active ->
        progress.filter { (path, value) ->
          value.total > 0 && value.action == active[path] && !folders.isDraining(path)
        }
      }
      .stateIn(scope, SharingStarted.Eagerly, emptyMap())
  private val _state = MutableStateFlow(Hider.State.VISIBLE)
  private val _appHiderError = MutableStateFlow(0)
  private val _fileHiderError = MutableStateFlow(0)

  var initialized = false
    private set

  val state = _state.asStateFlow()
  val folderStates
    get() = folders.states

  val appStates
    get() = apps.states

  val appHiderError = _appHiderError.asStateFlow()
  val fileHiderError = _fileHiderError.asStateFlow()

  val stateLiveData: LiveData<Hider.State> by lazy { state.asLiveData() }

  val appStatesLiveData: LiveData<Map<String, Hider.State>> by lazy { appStates.asLiveData() }

  fun init(context: Context = applicationContext) {
    if (initialized) return
    val appContext = context.applicationContext
    _state.value = computeState(folderStates.value, appStates.value)
    scope.launch { combine(folderStates, appStates, ::computeState).collect { _state.value = it } }
    val settings = settingsRepo.settings.value
    appHider = buildAppHider(appContext, settings.appHiderMode)
    fileHider = buildFileHider(appContext, settings.fileHiderMode)
    startConfigObservers(appContext)
    initialized = true
    scope.launch { activate(_appHiderError, appHider::activate) }
    scope.launch { activate(_fileHiderError, fileHider::activate) }
  }

  fun getState(): Hider.State = _state.value

  fun removeManagedApp(pkgName: String) =
    apps.removeVisible(pkgName, hiderStateRepo::removeManagedApp)

  fun removeManagedFolder(path: String) =
    folders.removeVisible(path, hiderStateRepo::removeManagedFolder)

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

  /**
   * Switches the active app profile.
   *
   * When apps are currently hidden (every managed app is hidden), apps of the old profile that are
   * not in [profile] are revealed and removed from the managed list, and apps of [profile] that are
   * not hidden yet are hidden. A failed step aborts the switch without touching the stored profile.
   * While visible, only the managed app list is replaced by [profile]'s apps.
   */
  fun switchProfile(context: Context, profile: AppProfile, external: Boolean = false) {
    scope.launch {
      val previousProfileId = hiderStateRepo.activeProfileId.value
      val previousHidden = hiderStateRepo.hiddenApps.value
      val currentState = computeState(folders.states.value, apps.states.value)
      if (currentState == Hider.State.PROCESSING) {
        Log.w(TAG, "Profile switch ignored while hiding is in progress.")
        return@launch
      }

      val newApps = profile.apps.mapTo(mutableSetOf(), AppKey::canonicalize)

      if (currentState == Hider.State.HIDDEN) {
        val toReveal = previousHidden - newApps
        val toHide = newApps - previousHidden
        automation.processingStarted()
        try {
          // Switch the managed list first: updateHidden() only records keys that are managed,
          // so the new profile's apps must be managed before they can be hidden. activateProfile
          // intersects the recorded hidden set with the new managed list, which drops the apps
          // that are about to be revealed; they are revealed below.
          if (toReveal.isNotEmpty()) {
            // Revealing must happen while the old profile is still active so the items can be
            // stopped and removed from the hidden set; then the managed list is switched.
            if (!persistApps(toReveal, Hider.Action.UNHIDE, external)) {
              abortProfileSwitch(profile, previousProfileId)
              return@launch
            }
          }
          hiderStateRepo.activateProfile(profile)
          if (toHide.isNotEmpty() && !persistApps(toHide, Hider.Action.HIDE, external)) {
            // Undo: reveal the freshly hidden apps, restore the previous profile so its apps are
            // managed again, then re-hide the apps that had been revealed (their hidden record
            // is only kept while they are managed).
            persistApps(toHide - previousHidden, Hider.Action.UNHIDE, external)
            abortProfileSwitch(profile, previousProfileId)
            if (toReveal.isNotEmpty()) persistApps(toReveal, Hider.Action.HIDE, external)
            return@launch
          }
          automation.profileSwitched(profile, external)
        } finally {
          automation.processingFinished()
        }
        return@launch
      }

      // Visible: just swap the managed list, no hide/reveal side effects.
      hiderStateRepo.activateProfile(profile)
      automation.profileSwitched(profile, external)
    }
  }

  private suspend fun abortProfileSwitch(profile: AppProfile, previousProfileId: String?) {
    // Save the profile so its apps stay available, but keep the previous one active.
    if (hiderStateRepo.profiles.value.none { it.id == profile.id }) {
      hiderStateRepo.saveProfile(profile)
    }
    if (previousProfileId != null) {
      hiderStateRepo.profiles.value
        .find { it.id == previousProfileId }
        ?.let { hiderStateRepo.activateProfile(it) }
    }
  }

  private suspend fun persistApps(
    keys: Set<String>,
    action: Hider.Action,
    external: Boolean,
  ): Boolean {
    if (!activate(_appHiderError, appHider::activate, showToast = true)) return false
    val completed =
      try {
        withContext(Dispatchers.IO) { appHider.process(keys, action) }
        keys
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to $action apps for profile: ${e.message}")
        return false
      }
    val count = hiderStateRepo.updateHidden(Target.APP, completed, action)
    if (count > 0) automation.itemsChanged(Target.APP, action, count, external)
    recordActivity(action)
    return true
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
      val empty = target == Hider.Scope.ALL && !apps.hasManagedItems && !folders.hasManagedItems
      var changed = false

      // Only new batches invoke this callback. Joining existing work must not duplicate events.
      suspend fun runBatch(kind: Target, keys: Set<String>): Set<String> {
        val completed =
          when (kind) {
            Target.APP -> runApps(keys, action)
            Target.FOLDER -> runFolders(keys, action)
          }
        if (completed.isEmpty()) return completed
        val count = hiderStateRepo.updateHidden(kind, completed, action)
        if (count > 0) {
          changed = true
          automation.itemsChanged(kind, action, count, external)
        }
        recordActivity(action)
        return completed
      }

      automation.processingStarted()
      try {
        val appJobs =
          if (target == Hider.Scope.FILES) emptyList()
          else apps.start(action, items, force) { runBatch(Target.APP, it) }
        val folderJobs =
          if (target == Hider.Scope.APPS) emptyList()
          else folders.start(action, items, force) { runBatch(Target.FOLDER, it) }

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
              empty -> R.string.nothing_to_hide_toast
              action == Hider.Action.HIDE -> R.string.hidden_toast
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

  private suspend fun runApps(keys: Set<String>, action: Hider.Action): Set<String> {
    val hider = appHider
    if (!activate(_appHiderError, hider::activate, showToast = true)) return emptySet()
    withContext(Dispatchers.IO) { hider.process(keys, action) }
    return keys
  }

  private suspend fun runFolders(keys: Set<String>, action: Hider.Action): Set<String> {
    val hider = fileHider
    if (!activate(_fileHiderError, hider::activate, showToast = true)) return emptySet()
    return try {
      withContext(Dispatchers.IO) { hider.process(keys, action) }
    } finally {
      _folderProgress.update { it - keys }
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

  private suspend fun activate(
    error: MutableStateFlow<Int>,
    activate: suspend () -> ActivationResult,
    showToast: Boolean = false,
  ): Boolean {
    val result = withContext(Dispatchers.IO) { activate() }
    error.value = if (result.success) 0 else result.msgResId
    if (!result.success && showToast) {
      Toast.makeText(applicationContext, result.msgResId, Toast.LENGTH_LONG).show()
    }
    return result.success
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
          activate(_appHiderError, hider::activate)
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
          activate(_fileHiderError, hider::activate)
        }
    }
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
    FileHider.build(context, mode, settingsRepo.settings.value) { progress ->
      _folderProgress.update { it + progress }
    }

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

  companion object {
    private const val TAG = "Hider"

    internal fun computeState(
      folderStates: Map<String, Hider.State>,
      appStates: Map<String, Hider.State>,
    ): Hider.State {
      fun contains(state: Hider.State) =
        folderStates.containsValue(state) || appStates.containsValue(state)

      return when {
        contains(Hider.State.PROCESSING) -> Hider.State.PROCESSING
        folderStates.isEmpty() && appStates.isEmpty() -> Hider.State.VISIBLE
        contains(Hider.State.VISIBLE) -> Hider.State.VISIBLE
        else -> Hider.State.HIDDEN
      }
    }
  }
}
