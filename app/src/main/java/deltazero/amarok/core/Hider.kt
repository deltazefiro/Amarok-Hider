package deltazero.amarok.core

import android.content.Context
import androidx.lifecycle.LiveData
import deltazero.amarok.apphider.AppHiderMode
import deltazero.amarok.filehider.FileHiderMode
import deltazero.amarok.filehider.FileProgress
import kotlinx.coroutines.flow.StateFlow

object Hider {

  private lateinit var controller: HiderController

  @JvmField var initialized = false

  enum class State {
    HIDDEN,
    VISIBLE,
    PROCESSING,
  }

  enum class Scope {
    ALL,
    APPS,
    FILES,
  }

  enum class Action {
    HIDE,
    UNHIDE,
  }

  @JvmStatic
  fun install(controller: HiderController) {
    this.controller = controller
    initialized = controller.initialized
  }

  @get:JvmName("stateFlow")
  val state: StateFlow<State>
    get() = controller.state

  val folderStates: StateFlow<Map<String, State>>
    get() = controller.folderStates

  val folderActions: StateFlow<Map<String, Action>>
    get() = controller.folderActions

  val appActions: StateFlow<Map<String, Action>>
    get() = controller.appActions

  val folderProgress: StateFlow<Map<String, FileProgress>>
    get() = controller.folderProgress

  val appStates: StateFlow<Map<String, State>>
    get() = controller.appStates

  val appHiderError: StateFlow<Int>
    get() = controller.appHiderError

  val fileHiderError: StateFlow<Int>
    get() = controller.fileHiderError

  @JvmStatic val stateLiveData: LiveData<State> by lazy { controller.stateLiveData }

  @JvmStatic
  val appStatesLiveData: LiveData<Map<String, State>> by lazy { controller.appStatesLiveData }

  @JvmStatic
  fun init(context: Context) {
    controller.init(context)
    initialized = controller.initialized
  }

  @JvmStatic fun getState(): State = controller.getState()

  @JvmStatic
  fun processAll(
    context: Context,
    action: Action,
    target: Scope = Scope.ALL,
    external: Boolean = false,
  ) = controller.processAll(context, action, target, external)

  @JvmStatic
  fun processApps(context: Context, pkgNames: Set<String>, action: Action) =
    controller.processApps(context, pkgNames, action)

  @JvmStatic
  fun processFolders(context: Context, paths: Set<String>, action: Action) =
    controller.processFolders(context, paths, action)

  fun removeManagedApp(pkgName: String) = controller.removeManagedApp(pkgName)

  fun removeManagedFolder(path: String) = controller.removeManagedFolder(path)

  fun forceUnhide(context: Context) = controller.forceUnhide(context)

  fun switchProfile(context: Context, profile: AppProfile, external: Boolean = false) =
    controller.switchProfile(context, profile, external)

  @JvmStatic suspend fun switchAppHider(mode: AppHiderMode) = controller.switchAppHider(mode)

  @JvmStatic suspend fun switchFileHider(mode: FileHiderMode) = controller.switchFileHider(mode)
}
