# Amarok Project Overview

Current limitations: [Development notices](dev-notice.md).

## Hiding Management

**Files:** `app/src/main/java/deltazero/amarok/core/Hider.kt`, `HiderController.kt`, `HiderStateRepository.kt`, `SettingsRepository.kt`, `ActivityRepository.kt`

The DataStore-backed repositories own persisted facts. `HiderController` (`@Singleton`, Hilt-injected) owns active hider strategies, activation errors, transient processing state, and hide/unhide orchestration using coroutines. `Hider` is a thin static facade that delegates to `HiderController` for entrypoints that lack DI access.

- **Persisted configuration:** `SettingsRepository.settings: StateFlow<SettingsSnapshot>` owns settings such as hider modes, XHide flags, quick-hide settings, security settings, appearance, and updates.
- **Persisted hide model:** `HiderStateRepository` owns `managedApps`, `managedFolders`, `hiddenApps`, and `hiddenFolders`. Managed items are user configuration; hidden sets are the persisted result of successful `Hider` operations.
- **Persisted activity (dashboard):** `ActivityRepository` (DataStore `activity`) owns `lastHiddenAt`, `lastRevealedAt`, and `revealDays` (set of `LocalDate`s on which an unhide occurred, pruned to a 371-day window). `HiderController` stamps these via `recordActivity()` after a successful `processAll/processApps/processFolders` (only when something was actually processed). Consumed by `MainViewModel` for the dashboard's relative action time, weekly rate, and reveal heatmap. The rate counts distinct reveal days in the last 30 days × 7/30, not individual actions; it uses locale-aware numbers with at most one decimal. Timestamp-only writes do not reparse reveal history.
- **State:** `Hider.state: StateFlow<State>` — derived from repository-backed app/folder state plus transient per-item processing sets. Aggregate state stays `PROCESSING` until all active targets finish. The Dashboard pill uses this state; the hero reads persisted counts instead.
- **Unified process:** `Hider.processAll(context, Hider.Action)` computes all managed app/folder targets, marks them processing up front, then runs app and folder hider work concurrently; blocking I/O runs on `Dispatchers.IO`.
- **Targeted operations:** `Hider.processApps()` and `Hider.processFolders()` handle explicit app/folder sets. They ignore keys already processing, but no longer block different keys.
- **Per-item state:** `Hider.appStates` and `Hider.folderStates` are `StateFlow<Map<String, Hider.State>>`, derived from managed sets, hidden sets, and transient processing sets.
- **Mode source of truth:** hider modes are read from `SettingsRepository.settings`; ViewModels should use settings flows for display. `Hider` keeps only active strategy instances and observes settings changes to rebuild/reactivate them.
- **Strategy ownership:** `HiderController` receives `settingsRepo` and `hiderStateRepo` via Hilt; `Hider.init(context)` triggers it to build the selected app/file hiders, observe relevant settings, and attempt one activation pass. `switchAppHider()` / `switchFileHider()` only persist desired modes; the settings observer rebuilds/reactivates strategies.
- **State observation:** `Hider.stateLiveData` / `Hider.appStatesLiveData` expose LiveData bridges for UI observers.

## File Hiding Implementations

**Directory:** `app/src/main/java/deltazero/amarok/filehider/`

- **Interface:** `FileHider` (sealed interface) with `suspend fun activate()` and `suspend fun process(targetDirs, Hider.Action)`.
- **Mode enum:** `FileHiderMode` — `NONE`, `OBFUSCATE`, `NOMEDIA`, `CHMOD` with string keys.
- **Implementations (all implement `FileHider`):**
    - `NoneFileHider.kt` — no-op
    - `ObfuscateFileHider.kt` — Base64 filename encoding + optional content obfuscation
    - `NoMediaFileHider.kt` — creates/removes .nomedia files
    - `ChmodFileHider.kt` — changes file permissions via root
- **Factory:** `FileHider.build(context, mode)` creates instances from enum values.

## App Hiding Implementations

**Directory:** `app/src/main/java/deltazero/amarok/apphider/`

- **Interface:** `AppHider` (sealed interface) with `suspend fun activate()` and `suspend fun process(pkgNames, Hider.Action)`.
- **Mode enum:** `AppHiderMode` — `NONE`, `ROOT`, `SHIZUKU`, `DHIZUKU` with string keys.
- **Implementations (all implement `AppHider`):**
    - `NoneAppHider.kt` — no-op
    - `RootAppHider.kt` — pm disable/hide via libsu
    - `ShizukuAppHider.kt` — IPackageManager via Shizuku reflection
    - `DhizukuAppHider.kt` — DevicePolicyManager via Dhizuku
- **Factory:** `AppHider.build(context, mode, options)` creates configured instances from enum values.

## Core Types

- **`apphider/AppHider.kt`:** `AppHiderOptions` carries app-specific runtime policy like `disableOnly`.
- **`core/ActivationResult.kt`:** Data class — `ActivationResult(success, msgResId)`.
- **`utils/ShellExt.kt`:** Coroutine bridges — `Shell.Job.await()`, `awaitShell()`.

## Main UI — Single Activity with NavHost

**Entry:** `app/src/main/java/deltazero/amarok/ui/MainActivity.kt`

The app uses a single `MainActivity` that hosts a bottom-navigation `NavHost` with four tabs:

| Tab | Screen | File |
|-----|--------|------|
| Dashboard | `DashboardScreen` | `DashboardScreen.kt` |
| Apps | `AppsScreen` | `AppsScreen.kt` |
| Files | `FilesScreen` | `FilesScreen.kt` |
| Settings | `SettingsScreen` | `settings/SettingsScreen.kt` |

**Navigation setup:** `AmarokNavigation.kt` defines routes and the bottom nav bar; `MainActivity.kt` hosts the `NavHost`. Tab transitions follow bottom-bar order using layout-relative start/end slides, including RTL layouts. Non-tab routes use fade-through transitions. The host consumes its scaffold padding's window insets so tab scaffolds do not add system-bar spacing twice.

**Bulk actions:** The scaffold’s `HideRevealBar` targets everything on Dashboard, apps on Apps, and folders on Files. It disappears on empty lists, Settings, and the picker. Partial visibility enables both actions. Processing blocks input immediately; the spinner delay continues across tabs only while the selected scope stays busy.

**ViewModels:**
- `MainViewModel.kt` — managed and hidden counts, hider mode names, and activity labels for `DashboardScreen`.
- `AppsViewModel.kt` — resolved managed apps, hidden membership, and per-app actions. The pill reads processing from `Hider.appStates`.
- `FilesViewModel.kt` — managed folders list, per-folder hidden/processing state, add/remove/hide/unhide actions
- `settings/SettingsViewModel.kt` — settings state and action methods
- `AppPickerViewModel.kt` — app picker for selecting which apps to hide (used by `AppPickerScreen`)

**Files:** Grouped rows offer Hide or Reveal. Only visible, idle folders allow swipe removal. Starting a hide cancels pending removal.

**Dashboard:** The hero shows Hidden, Partial, or Visible from persisted counts. Apps and folders can commit separately, so Partial can appear while the pill is busy. The History header reserves space for the weekly rate and ellipsizes its title. The heatmap caches locale-aligned calendar dates and keeps each month label in its week column.

**App picker:** `AppPickerScreen.kt` — navigated to from `AppsScreen`'s edit button via NavHost route `app_picker`.

**App icons:** `AppInfoUtil` publishes metadata without decoding icons. `PackageAppIcon.kt` loads icons on IO for composed picker rows, app-grid cells, and dashboard previews, with fixed-size fallbacks on initial/reset loads or when unavailable. Requests reset when the package name or resource configuration changes; picker and grid icons also reload after a successful metadata refresh, keeping the existing drawable visible during that reload. Dashboard requests use package identity and configuration only. Drawables stay local to each composed item, without a shared cache. Metadata enumeration and label loading remain eager.

## Settings and Persistence

- Settings persistence is handled by `SettingsRepository.kt` using Preferences DataStore. It exposes a typed `SettingsSnapshot` flow and setter methods.
- Hide-model persistence is handled by `HiderStateRepository.kt` using Preferences DataStore. It exposes managed/hidden app and folder flows plus managed-item mutation helpers.
- Compose hosts (`MainActivity`, `SetPasswordFragment`, and `PasswordAuthFragment`) observe settings and pass `dynamicColor` to `AmarokTheme`. Changes update Compose immediately: enabled uses wallpaper colours on Android 12+, while disabled or unsupported uses Amarok's palette. View-based activity colours are applied at startup and still require a restart.
- UI is implemented under `app/src/main/java/deltazero/amarok/ui/settings/`.
- `SettingsRoute.kt` wires the screen to `SettingsViewModel`, platform callbacks, and update checks.
- `SettingsScreen.kt` owns the scaffold and section ordering.
- `settings/sections/*.kt` holds one composable file per preference category.
- `SettingsState.kt` groups `SettingsUiState` into section-specific sub-states; `SettingsActions.kt` mirrors that with section action bundles.
- Business logic for settings is in `SettingsViewModel.kt`, which derives `SettingsUiState` from repository and `Hider` flows. Actions persist settings through repositories.
- Activation is flow-driven: changing persisted app/file hider mode updates `SettingsRepository`; `Hider` observes the settings flow, rebuilds the active strategy, and updates activation error flows.

## Preference Categories

Settings sections are defined in `settings/sections/`:
- Workmode, XHide, Privacy, Quick Hide, Appearance, Update, About

### To Add a New Setting

1. Add a key, field, default, decoder entry, and setter in `SettingsRepository.kt`.
2. Add the field to the appropriate section state in `SettingsState.kt` and a corresponding action method to `SettingsViewModel`.
3. Add the setting UI in the appropriate file under `settings/sections/`. Use `R.drawable.ic_null` as placeholder icon for new options.

## App Lock & Disguise

**Files:** `utils/SecurityUtil.kt`, `ui/SecurityAuthActivity.kt`, `CalendarActivity.kt`, `AmarokActivity.kt`

`SecurityUtil` holds two in-memory flags (`locked`, `disguised`), both defaulting to `true` so a
cold start is always locked/disguised. `unlock()` / `dismissDisguise()` clear them after auth;
`lockAndDisguise()` re-arms both. `AmarokActivity.onResume` checks `isDisguiseNeeded` →
`CalendarActivity`, else `isUnlockRequired` → `SecurityAuthActivity`. Both checks are bypassed when
`disableSecurityWhenUnhidden` is set and files are currently visible.

**Re-arm timing (`LockTrigger`, persisted as `lockTrigger`, default `SCREEN_OFF`):**
- `APP_BACKGROUND` — `ProcessLifecycleOwner` `ON_STOP` observer in `AmarokApplication` (covers screen-off too).
- `SCREEN_OFF` — `ScreenStatusReceiver` on `ACTION_SCREEN_OFF`.
- `ON_REOPEN` — no runtime trigger; relies on the cold-start default.

`SecurityUtil.onTrigger(trigger, settingsRepo)` calls `lockAndDisguise()` only when the trigger
matches the configured `lockTrigger`. UI is the "Lock when" dropdown in `PrivacySection`.

## XHide (`docs/xhide.md`)

Optional companion app + libxposed module for PackageManager query filtering.

- Main app: AIDL client; pushes hidden-app snapshots and reads status.
- Module app: AIDL service; writes snapshots to remote prefs and relays hook status.
- system_server hooks: filter PackageManager results and inject the status sentinel.

## Quick Hide (`docs/quick-hide.md`)

Multiple triggers for instant hide/unhide, all funneling into `Hider.processAll`:

- **Quick Hide Service / panic button:** `core/QuickHideController.kt` (single reactive authority over the service lifecycle) + `QuickHideService.kt` (dumb foreground overlay host)
- **Quick Settings Tile:** `QSTileService.kt`
- **Widget:** `ToggleWidget.kt`
- **Intent API:** `receivers/ActionReceiver.kt`
- **Auto Hide on Screen Off:** `receivers/ScreenStatusReceiver.kt` + `utils/AutoHideUtil.kt`
