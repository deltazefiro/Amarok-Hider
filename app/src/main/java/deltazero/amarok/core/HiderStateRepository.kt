package deltazero.amarok.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.hiderStateDataStore: DataStore<Preferences> by
  preferencesDataStore("hider_state")

/**
 * Persists managed item lists and hidden item lists. Kept in a separate DataStore from settings so
 * that frequent hide/unhide operations don't trigger spurious recompositions of the settings UI.
 */
@Singleton
class HiderStateRepository @Inject constructor(@ApplicationContext context: Context) {

  private val dataStore = context.applicationContext.hiderStateDataStore
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val managedApps: StateFlow<Set<String>> =
    dataStore.data
      .map { prefs -> prefs[Keys.MANAGED_APPS] ?: emptySet() }
      .stateIn(scope, SharingStarted.Eagerly, emptySet())

  val managedFolders: StateFlow<Set<String>> =
    dataStore.data
      .map { prefs -> prefs[Keys.MANAGED_FOLDERS] ?: emptySet() }
      .stateIn(scope, SharingStarted.Eagerly, emptySet())

  val hiddenApps: StateFlow<Set<String>> =
    dataStore.data
      .map { prefs ->
        val managed = prefs[Keys.MANAGED_APPS] ?: emptySet()
        (prefs[Keys.HIDDEN_APPS] ?: emptySet()).intersect(managed)
      }
      .stateIn(scope, SharingStarted.Eagerly, emptySet())

  val hiddenFolders: StateFlow<Set<String>> =
    dataStore.data
      .map { prefs ->
        val managed = prefs[Keys.MANAGED_FOLDERS] ?: emptySet()
        (prefs[Keys.HIDDEN_FOLDERS] ?: emptySet()).intersect(managed)
      }
      .stateIn(scope, SharingStarted.Eagerly, emptySet())

  // Called once at startup to ensure disk data is loaded before synchronous callers use .value.
  suspend fun awaitLoaded() {
    dataStore.data.first()
  }

  // Setters

  suspend fun setManagedApps(apps: Set<String>) =
    dataStore.edit {
      it[Keys.MANAGED_APPS] = apps
      it[Keys.HIDDEN_APPS] = (it[Keys.HIDDEN_APPS] ?: emptySet()).intersect(apps)
    }

  suspend fun addManagedApp(pkgName: String) =
    dataStore.edit { prefs ->
      prefs[Keys.MANAGED_APPS] = (prefs[Keys.MANAGED_APPS] ?: emptySet()) + pkgName
    }

  internal suspend fun removeManagedApp(pkgName: String) =
    removeVisible(pkgName, Keys.MANAGED_APPS, Keys.HIDDEN_APPS, managedApps)

  suspend fun setManagedFolders(folders: Set<String>) =
    dataStore.edit {
      it[Keys.MANAGED_FOLDERS] = folders
      it[Keys.HIDDEN_FOLDERS] = (it[Keys.HIDDEN_FOLDERS] ?: emptySet()).intersect(folders)
    }

  suspend fun addManagedFolder(path: String) =
    dataStore.edit { prefs ->
      prefs[Keys.MANAGED_FOLDERS] = (prefs[Keys.MANAGED_FOLDERS] ?: emptySet()) + path
    }

  internal suspend fun removeManagedFolder(path: String) =
    removeVisible(path, Keys.MANAGED_FOLDERS, Keys.HIDDEN_FOLDERS, managedFolders)

  private suspend fun removeVisible(
    key: String,
    managedKey: Preferences.Key<Set<String>>,
    hiddenKey: Preferences.Key<Set<String>>,
    managed: StateFlow<Set<String>>,
  ) {
    val updated =
      dataStore.edit { prefs ->
        if (key !in prefs[hiddenKey].orEmpty()) {
          prefs[managedKey] = prefs[managedKey].orEmpty() - key
        }
      }
    // Keep the controller's reservation until its target snapshot reflects the edit.
    if (key !in updated[managedKey].orEmpty()) managed.first { key !in it }
  }

  // Hidden-state writes must only be performed by Hider after the corresponding hide/unhide
  // side effect succeeds. UI and other callers should change managed items, not hidden state.
  suspend fun setHiddenApps(apps: Set<String>) =
    dataStore.edit { it[Keys.HIDDEN_APPS] = apps.intersect(it[Keys.MANAGED_APPS] ?: emptySet()) }

  suspend fun setHiddenFolders(folders: Set<String>) =
    dataStore.edit {
      it[Keys.HIDDEN_FOLDERS] = folders.intersect(it[Keys.MANAGED_FOLDERS] ?: emptySet())
    }

  suspend fun addManagedApps(apps: Set<String>) {
    if (apps.isEmpty()) return
    dataStore.edit { it[Keys.MANAGED_APPS] = (it[Keys.MANAGED_APPS] ?: emptySet()) + apps }
  }

  suspend fun removeManagedApps(apps: Set<String>) {
    if (apps.isEmpty()) return
    dataStore.edit {
      val managed = (it[Keys.MANAGED_APPS] ?: emptySet()) - apps
      it[Keys.MANAGED_APPS] = managed
      it[Keys.HIDDEN_APPS] = (it[Keys.HIDDEN_APPS] ?: emptySet()).intersect(managed)
    }
  }

  suspend fun addManagedFolders(folders: Set<String>) {
    if (folders.isEmpty()) return
    dataStore.edit { it[Keys.MANAGED_FOLDERS] = (it[Keys.MANAGED_FOLDERS] ?: emptySet()) + folders }
  }

  suspend fun removeManagedFolders(folders: Set<String>) {
    if (folders.isEmpty()) return
    dataStore.edit {
      val managed = (it[Keys.MANAGED_FOLDERS] ?: emptySet()) - folders
      it[Keys.MANAGED_FOLDERS] = managed
      it[Keys.HIDDEN_FOLDERS] = (it[Keys.HIDDEN_FOLDERS] ?: emptySet()).intersect(managed)
    }
  }

  enum class Target {
    APP,
    FOLDER,
  }

  enum class Visibility {
    HIDDEN,
    PARTIAL,
    VISIBLE,
  }

  // Managed lists can change during processing. Read all four sets at the same DataStore revision.
  suspend fun visibility(): Visibility {
    val prefs = dataStore.data.first()
    val apps = prefs[Keys.MANAGED_APPS].orEmpty()
    val folders = prefs[Keys.MANAGED_FOLDERS].orEmpty()
    val hiddenApps = prefs[Keys.HIDDEN_APPS].orEmpty()
    val hiddenFolders = prefs[Keys.HIDDEN_FOLDERS].orEmpty()
    val hidden = apps.count { it in hiddenApps } + folders.count { it in hiddenFolders }
    return when (hidden) {
      0 -> Visibility.VISIBLE
      apps.size + folders.size -> Visibility.HIDDEN
      else -> Visibility.PARTIAL
    }
  }

  suspend fun updateHidden(target: Target, keys: Set<String>, action: Hider.Action): Int {
    val managedKey = if (target == Target.APP) Keys.MANAGED_APPS else Keys.MANAGED_FOLDERS
    val hiddenKey = if (target == Target.APP) Keys.HIDDEN_APPS else Keys.HIDDEN_FOLDERS
    var changed = 0
    dataStore.edit { prefs ->
      val managed = prefs[managedKey].orEmpty()
      val before = prefs[hiddenKey].orEmpty().intersect(managed)
      val after =
        when (action) {
          Hider.Action.HIDE -> before + keys.intersect(managed)
          Hider.Action.UNHIDE -> before - keys
        }
      prefs[hiddenKey] = after
      changed = kotlin.math.abs(after.size - before.size)
    }
    return changed
  }

  // Preference keys

  private object Keys {
    val MANAGED_APPS = stringSetPreferencesKey("hidePkgNames")
    val MANAGED_FOLDERS = stringSetPreferencesKey("hideFilePath")
    val HIDDEN_APPS = stringSetPreferencesKey("hiddenApps")
    val HIDDEN_FOLDERS = stringSetPreferencesKey("hiddenFolders")
  }
}
