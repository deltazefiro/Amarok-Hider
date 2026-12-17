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

  lateinit var managedApps: StateFlow<Set<String>>
    private set

  lateinit var managedFolders: StateFlow<Set<String>>
    private set

  lateinit var hiddenApps: StateFlow<Set<String>>
    private set

  lateinit var hiddenFolders: StateFlow<Set<String>>
    private set

  // Hider reads all four values synchronously when deciding how to handle a cold-start toggle.
  suspend fun load() {
    val prefs = dataStore.data.stateIn(scope)
    // App keys are stored as "<userId>:<pkg>"; legacy bare package names are user 0 entries.
    fun canonical(apps: Set<String>) = apps.mapTo(mutableSetOf(), ::canonicalAppKey)
    managedApps = prefs.map { canonical(it[Keys.MANAGED_APPS].orEmpty()) }.stateIn(scope)
    managedFolders = prefs.map { it[Keys.MANAGED_FOLDERS].orEmpty() }.stateIn(scope)
    hiddenApps =
      prefs
        .map {
          canonical(it[Keys.HIDDEN_APPS].orEmpty())
            .intersect(canonical(it[Keys.MANAGED_APPS].orEmpty()))
        }
        .stateIn(scope)
    hiddenFolders =
      prefs
        .map { it[Keys.HIDDEN_FOLDERS].orEmpty().intersect(it[Keys.MANAGED_FOLDERS].orEmpty()) }
        .stateIn(scope)
  }

  // Setters

  /** Managed app keys are `AppKey` strings (`"<userId>:<pkg>"`). */
  suspend fun setManagedApps(apps: Set<String>) =
    dataStore.edit {
      val keys = apps.mapTo(mutableSetOf(), ::canonicalAppKey)
      it[Keys.MANAGED_APPS] = keys
      it[Keys.HIDDEN_APPS] =
        (it[Keys.HIDDEN_APPS] ?: emptySet())
          .mapTo(mutableSetOf(), ::canonicalAppKey)
          .intersect(keys)
    }

  suspend fun addManagedApp(key: String) =
    dataStore.edit { prefs ->
      prefs[Keys.MANAGED_APPS] = (prefs[Keys.MANAGED_APPS] ?: emptySet()) + AppKey.canonicalize(key)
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
    dataStore.edit {
      val keys = apps.mapTo(mutableSetOf(), ::canonicalAppKey)
      val managed =
        (it[Keys.MANAGED_APPS] ?: emptySet()).mapTo(mutableSetOf(), ::canonicalAppKey)
      it[Keys.HIDDEN_APPS] = keys.intersect(managed)
    }

  suspend fun setHiddenFolders(folders: Set<String>) =
    dataStore.edit {
      it[Keys.HIDDEN_FOLDERS] = folders.intersect(it[Keys.MANAGED_FOLDERS] ?: emptySet())
    }

  suspend fun addManagedApps(apps: Set<String>) {
    if (apps.isEmpty()) return
    val keys = apps.map(::canonicalAppKey).toSet()
    dataStore.edit {
      it[Keys.MANAGED_APPS] =
        (it[Keys.MANAGED_APPS] ?: emptySet()).mapTo(mutableSetOf(), ::canonicalAppKey) + keys
    }
  }

  suspend fun removeManagedApps(apps: Set<String>) {
    if (apps.isEmpty()) return
    val keys = apps.map(::canonicalAppKey).toSet()
    dataStore.edit {
      val managed = (it[Keys.MANAGED_APPS] ?: emptySet()).mapTo(mutableSetOf(), ::canonicalAppKey) - keys
      it[Keys.MANAGED_APPS] = managed
      it[Keys.HIDDEN_APPS] =
        (it[Keys.HIDDEN_APPS] ?: emptySet())
          .mapTo(mutableSetOf(), ::canonicalAppKey)
          .intersect(managed)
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
      val managed =
        if (target == Target.APP) prefs[managedKey].orEmpty().mapTo(mutableSetOf(), ::canonicalAppKey)
        else prefs[managedKey].orEmpty()
      val before =
        (prefs[hiddenKey].orEmpty().mapTo(mutableSetOf(), ::canonicalAppKey)).intersect(managed)
      val after =
        when (action) {
          Hider.Action.HIDE ->
            before + keys.map(::canonicalAppKey).filterTo(mutableSetOf()) { it in managed }
          Hider.Action.UNHIDE -> before - keys.map(::canonicalAppKey).toSet()
        }
      prefs[hiddenKey] = after
      changed = kotlin.math.abs(after.size - before.size)
    }
    return changed
  }

  private fun canonicalAppKey(value: String) = AppKey.canonicalize(value)

  // Preference keys

  private object Keys {
    val MANAGED_APPS = stringSetPreferencesKey("hidePkgNames")
    val MANAGED_FOLDERS = stringSetPreferencesKey("hideFilePath")
    val HIDDEN_APPS = stringSetPreferencesKey("hiddenApps")
    val HIDDEN_FOLDERS = stringSetPreferencesKey("hiddenFolders")
  }
}
