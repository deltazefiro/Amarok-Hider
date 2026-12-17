package deltazero.amarok.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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

  /** Saved profiles of managed app lists; the current managed list is the active profile. */
  lateinit var profiles: StateFlow<List<AppProfile>>
    private set

  lateinit var activeProfileId: StateFlow<String?>
    private set

  // Hider reads all four values synchronously when deciding how to handle a cold-start toggle.
  suspend fun load() {
    val prefs = dataStore.data.stateIn(scope)
    // App keys are stored as "<userId>:<pkg>"; legacy bare package names are user 0 entries.
    fun canonical(apps: Set<String>) = apps.mapTo(mutableSetOf(), AppKey::canonicalize)
    managedApps = prefs.map { canonical(it[Keys.MANAGED_APPS].orEmpty()) }.stateIn(scope)
    managedFolders = prefs.map { it[Keys.MANAGED_FOLDERS].orEmpty() }.stateIn(scope)
    ensureDefaultProfile()
    profiles = prefs.map { AppProfile.decode(it[Keys.PROFILES]) }.stateIn(scope)
    activeProfileId = prefs.map { it[Keys.ACTIVE_PROFILE] }.stateIn(scope)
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
      val keys = apps.mapTo(mutableSetOf(), AppKey::canonicalize)
      it[Keys.MANAGED_APPS] = keys
      it[Keys.HIDDEN_APPS] =
        (it[Keys.HIDDEN_APPS] ?: emptySet())
          .mapTo(mutableSetOf(), AppKey::canonicalize)
          .intersect(keys)
    }

  suspend fun addManagedApp(key: String) =
    dataStore.edit { prefs ->
      val managed = (prefs[Keys.MANAGED_APPS] ?: emptySet()) + AppKey.canonicalize(key)
      prefs[Keys.MANAGED_APPS] = managed
      syncActiveProfileApps(prefs, managed)
    }

  internal suspend fun removeManagedApp(key: String) =
    removeVisible(AppKey.canonicalize(key), Keys.MANAGED_APPS, Keys.HIDDEN_APPS, managedApps)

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

  // App profiles (named sets of managed apps)

  /**
   * Saves [profile] (add or replace by id) and, when it is the active profile, writes its apps as
   * the managed list. Hidden membership is intersected with the new managed list.
   */
  suspend fun saveProfile(profile: AppProfile) =
    dataStore.edit { prefs ->
      val list = AppProfile.decode(prefs[Keys.PROFILES]).filterNot { it.id == profile.id } + profile
      prefs[Keys.PROFILES] = AppProfile.encode(list)
      if (prefs[Keys.ACTIVE_PROFILE] == profile.id) applyProfileApps(prefs, profile.apps)
    }

  /**
   * Deletes profile [id]. When the list becomes empty a fresh default empty profile is created and
   * activated, so there is always at least one profile. Deleting the active profile hands the
   * active role to the first remaining profile; hidden membership is intersected with its apps.
   */
  suspend fun deleteProfile(id: String) =
    dataStore.edit { prefs ->
      val all = AppProfile.decode(prefs[Keys.PROFILES])
      val wasActive = prefs[Keys.ACTIVE_PROFILE] == id
      val remaining = all.filterNot { it.id == id }
      if (remaining.isEmpty()) {
        val fallback = AppProfile(name = AppProfile.DEFAULT_NAME, apps = emptySet())
        prefs[Keys.PROFILES] = AppProfile.encode(listOf(fallback))
        prefs[Keys.ACTIVE_PROFILE] = fallback.id
        applyProfileApps(prefs, emptySet())
      } else {
        prefs[Keys.PROFILES] = AppProfile.encode(remaining)
        if (wasActive) {
          prefs[Keys.ACTIVE_PROFILE] = remaining.first().id
          applyProfileApps(prefs, remaining.first().apps)
        }
      }
    }

  /**
   * Every install starts with one default empty profile. Runs at load time so a fresh install, a
   * legacy upgrade (no profiles yet) and an emptied profile list always converge to one default.
   * When a default already exists (normal startup), nothing is written.
   */
  private suspend fun ensureDefaultProfile() {
    val current = dataStore.data.first()
    val existing = AppProfile.decode(current[Keys.PROFILES])
    val activeMissing =
      existing.isEmpty() || current[Keys.ACTIVE_PROFILE] !in existing.map { it.id }
    if (!activeMissing) return
    dataStore.edit { prefs ->
      val list = AppProfile.decode(prefs[Keys.PROFILES])
      if (list.isEmpty()) {
        val profile = AppProfile(name = AppProfile.DEFAULT_NAME, apps = emptySet())
        prefs[Keys.PROFILES] = AppProfile.encode(listOf(profile))
        prefs[Keys.ACTIVE_PROFILE] = profile.id
      } else if (prefs[Keys.ACTIVE_PROFILE] !in list.map { it.id }) {
        prefs[Keys.ACTIVE_PROFILE] = list.first().id
      }
    }
  }

  /** Creates an empty profile (new profiles never inherit the current apps) and returns it. */
  suspend fun createEmptyProfile(name: String): AppProfile {
    val profile = AppProfile(name = name, apps = emptySet())
    saveProfile(profile)
    return profile
  }

  /** Saves a new profile built from [profile] (clone) and returns it. */
  suspend fun createProfile(profile: AppProfile): AppProfile {
    saveProfile(profile)
    return profile
  }

  /** Writes the active profile id and its app list as the managed list (no hide/unhide here). */
  suspend fun activateProfile(profile: AppProfile) =
    dataStore.edit { prefs ->
      prefs[Keys.ACTIVE_PROFILE] = profile.id
      if (profile !in AppProfile.decode(prefs[Keys.PROFILES])) {
        val list = AppProfile.decode(prefs[Keys.PROFILES]) + profile
        prefs[Keys.PROFILES] = AppProfile.encode(list)
      }
      applyProfileApps(prefs, profile.apps)
    }

  /**
   * Keeps the active profile's app list in sync while the user edits the managed list with the app
   * picker (adding/removing apps in the current profile). Profiles that are not active are
   * untouched.
   */
  private fun syncActiveProfileApps(prefs: MutablePreferences, apps: Set<String>) {
    val activeId = prefs[Keys.ACTIVE_PROFILE] ?: return
    val list = AppProfile.decode(prefs[Keys.PROFILES])
    val index = list.indexOfFirst { it.id == activeId }
    if (index < 0) return
    val keys = apps.mapTo(mutableSetOf(), AppKey::canonicalize)
    prefs[Keys.PROFILES] =
      AppProfile.encode(list.toMutableList().also { it[index] = it[index].copy(apps = keys) })
  }

  private fun applyProfileApps(prefs: MutablePreferences, apps: Set<String>) {
    val keys = apps.mapTo(mutableSetOf(), AppKey::canonicalize)
    prefs[Keys.MANAGED_APPS] = keys
    prefs[Keys.HIDDEN_APPS] =
      (prefs[Keys.HIDDEN_APPS] ?: emptySet())
        .mapTo(mutableSetOf(), AppKey::canonicalize)
        .intersect(keys)
  }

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
          if (managedKey == Keys.MANAGED_APPS) {
            syncActiveProfileApps(prefs, prefs[managedKey].orEmpty())
          }
        }
      }
    // Keep the controller's reservation until its target snapshot reflects the edit.
    if (key !in updated[managedKey].orEmpty()) managed.first { key !in it }
  }

  // Hidden-state writes must only be performed by Hider after the corresponding hide/unhide
  // side effect succeeds. UI and other callers should change managed items, not hidden state.
  suspend fun setHiddenApps(apps: Set<String>) =
    dataStore.edit {
      val keys = apps.mapTo(mutableSetOf(), AppKey::canonicalize)
      val managed =
        (it[Keys.MANAGED_APPS] ?: emptySet()).mapTo(mutableSetOf(), AppKey::canonicalize)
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
      val managed =
        (it[Keys.MANAGED_APPS] ?: emptySet()).mapTo(mutableSetOf(), ::canonicalAppKey) - keys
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
    val apps = prefs.apps(Keys.MANAGED_APPS)
    val folders = prefs[Keys.MANAGED_FOLDERS].orEmpty()
    val hiddenApps = prefs.apps(Keys.HIDDEN_APPS)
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
        if (target == Target.APP) {
          prefs.apps(managedKey).also { prefs[managedKey] = it }
        } else {
          prefs[managedKey].orEmpty()
        }
      val before = prefs.apps(hiddenKey).intersect(managed)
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

  private fun Preferences.apps(key: Preferences.Key<Set<String>>) =
    this[key].orEmpty().mapTo(mutableSetOf(), ::canonicalAppKey)

  private fun canonicalAppKey(value: String) = AppKey.canonicalize(value)

  // Preference keys

  private object Keys {
    val MANAGED_APPS = stringSetPreferencesKey("hidePkgNames")
    val MANAGED_FOLDERS = stringSetPreferencesKey("hideFilePath")
    val HIDDEN_APPS = stringSetPreferencesKey("hiddenApps")
    val HIDDEN_FOLDERS = stringSetPreferencesKey("hiddenFolders")
    val PROFILES = stringPreferencesKey("appProfiles")
    val ACTIVE_PROFILE = stringPreferencesKey("activeProfileId")
  }
}
