# Amarok Project Overview

## User documentation

The VuePress site lives in `docs/user/`. Keep the [English](user/README.md) and
[简体中文](user/zh-CN/README.md) page filenames in sync so the language switcher
opens the matching page.

From `docs/user/` with Node.js 22, run `corepack pnpm install --frozen-lockfile`,
then `corepack pnpm docs:dev` to preview or `corepack pnpm docs:build` to build.
On pushes to `main`, the [Pages workflow](../.github/workflows/docs.yml) publishes
only `docs/user/.vuepress/dist/`.

## Hiding Management

**Files:** `app/src/main/java/deltazero/amarok/core/Hider.kt`, `HiderController.kt`, `HiderOperations.kt`, `HiderStateRepository.kt`, `SettingsRepository.kt`, `ActivityRepository.kt`

DataStore holds settings (`SettingsRepository`), managed and hidden sets (`HiderStateRepository`), and dashboard activity (`ActivityRepository`). The Hilt singleton `HiderController` owns active strategies, errors, and transient processing state. `Hider` is its static facade.

- **Recorded outcomes:** Managed sets are user selections. Hidden sets and History record controller outcomes, not verified success for every target. Obfuscate can log a folder failure and continue. Requests with no targets skip History. A reversal or Force reveal can record activity even if persisted membership stays the same. [Automation commands](quick-hide.md#shell-commands) require a recorded visibility change.
- **History:** `ActivityRepository` keeps `lastHiddenAt`, `lastRevealedAt`, and distinct `revealDays` over 371 days. Timestamp-only writes do not reparse the dates. `MainViewModel` computes the weekly rate as distinct reveal days in the last 30 days × 7/30, formatted locally with at most one decimal.
- **State:** `Hider.appActions` and `Hider.folderActions` map in-flight keys to their destinations. Per-item states combine these maps with managed and hidden membership. Aggregate `Hider.state` stays `PROCESSING` until both scopes are idle.
- **Bulk actions:** `Hider.processAll(context, action, target, external)` requests a final state for apps, files, or both (default). Each category has its own `HiderOperations`. Matching batches continue; opposite batches are cancelled and their keys retargeted even if the hidden set hasn't changed. Replacements wait for all overlapping writers, including those draining after earlier reversals. Submitted shell commands finish before the next writer starts. A completed batch stays reserved until the hidden-state flow reflects its writes.
- **Force reveal:** Settings requests a reveal for every managed item regardless of recorded state. Active reveals continue; conflicting hides are reversed.
- **Targeted actions:** `processApps()` and `processFolders()` skip busy keys. Disjoint batches can run concurrently. Blocking I/O runs on `Dispatchers.IO`.
- **Removal:** The picker and Files request removal through `HiderController`. It reserves the key against targeted and bulk actions until the managed set reflects the write. DataStore checks hidden membership inside the edit so a completed hide cannot be lost to a stale UI snapshot.
- **Strategy ownership:** `Hider.init(context)` builds and activates the configured strategies. Mode switches persist settings; the controller observes changes and rebuilds the affected strategy. ViewModels read modes from `SettingsRepository.settings`.
- **State observation:** `Hider.stateLiveData` / `Hider.appStatesLiveData` expose LiveData bridges for UI observers.

## File Hiding Implementations

**Directory:** `app/src/main/java/deltazero/amarok/filehider/`

- **Interface:** `FileHider` (sealed interface) with `suspend fun activate()` and `suspend fun process(targetDirs, Hider.Action): Set<String>`. The returned paths are the outcomes to record.
- **Mode enum:** `FileHiderMode` — `NONE`, `OBFUSCATE`, `NOMEDIA`, `CHMOD` with string keys.
- **Implementations (all implement `FileHider`):**
    - `NoneFileHider.kt` — no-op
    - `ObfuscateFileHider.kt` — Base64 filename encoding + optional content obfuscation. Both passes skip `.nomedia` and files already in the requested state. Cancellation is checked between entries, never between a file's rename and content changes. Files shows a spinner while queued, counting or without a positive total. Progress from a draining writer stays suppressed even if a second reversal restores its direction. The batch publishes all folder totals together, then reports eligible files visited, not verified successes. The controller clears progress when the batch ends.
    - `NoMediaFileHider.kt` — creates/removes .nomedia files
    - `ChmodFileHider.kt` — changes file permissions via root, recording only folders whose command succeeded.
- **Factory:** `FileHider.build(context, mode, settings, onProgress)` creates instances from enum values.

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

**Bulk actions:** The fixed-size `HideRevealBar` targets everything on Dashboard, apps on Apps, and folders on Files. It disappears on empty category lists, Settings, and the picker. It counts active items by destination so the inverse is immediately available. A single direction shows a spinner in its slot after 200 ms; mixed directions leave both actions available. Changing direction restarts the delay for both the spinner and Dashboard percentage. Automation uses committed outcomes, not those projected counts.

**ViewModels:**
- `MainViewModel.kt` — managed and hidden counts, hider mode names, and activity labels for `DashboardScreen`.
- `AppsViewModel.kt` — resolved managed apps, hidden membership, and per-app actions. The grid refreshes metadata on resume and tracks selections while the picker is open. It shows placeholders based on the managed count during initial loading or when a new selection has no matches in the cached package list.
- `FilesViewModel.kt` — managed folders list, per-folder hidden/processing state, add/remove/hide/unhide actions
- `settings/SettingsViewModel.kt` — settings state and action methods
- `AppPickerViewModel.kt` — app picker for selecting which apps to hide (used by `AppPickerScreen`)

**Files:** Only visible, idle folders allow swipe removal. Starting a hide dismisses an open confirmation. Once confirmed, the removal reservation excludes that folder from new hide/reveal actions.

**Dashboard:** The hero shows Partial during any operation, otherwise Hidden, Partial, or Visible from persisted counts. The count and the Partial bar use persisted membership. After 200 ms of Obfuscate progress, the timestamp gives way to the percentage of eligible files visited across reporting folders. The label follows their direction, or says Processing when they differ. Apps and folders still counting do not affect that percentage or label. Folder previews keep the first name, ellipsized alongside the overflow count when space allows. The History header reserves space for the weekly rate and ellipsizes its title. The heatmap caches locale-aligned calendar dates and keeps each month label in its week column.

**App picker:** `AppPickerScreen.kt` — navigated to from `AppsScreen`'s edit button via NavHost route `app_picker`. The picker and Files share `GroupedListItem` and allow removal only when the controller reports `VISIBLE`.

**App icons:** `AppInfoUtil` publishes metadata without decoding icons. `PackageAppIcon.kt` loads icons on IO for composed picker rows, app-grid cells, and dashboard previews, with fixed-size fallbacks on initial/reset loads or when unavailable. Requests reset when the package name or resource configuration changes; picker and grid icons also reload after a successful metadata refresh, keeping the existing drawable visible during that reload. Dashboard requests use package identity and configuration only. Drawables stay local to each composed item, without a shared cache. Metadata enumeration and label loading remain eager.

## Settings and Persistence

- The two password sheets share `PasswordSheet` for padding and the themed lock heading. Compose hosts (`MainActivity`, `CalendarActivity`, `SetPasswordFragment`, and `PasswordAuthFragment`) observe settings and pass `dynamicColor` to `AmarokTheme`. Changes update Compose immediately: enabled uses wallpaper colours on Android 12+, while disabled or unsupported uses Amarok's palette. View-based activity colours are applied at startup and still require a restart.
- UI is implemented under `app/src/main/java/deltazero/amarok/ui/settings/`.
- `SettingsRoute.kt` wires the screen to `SettingsViewModel`, platform callbacks, and update checks.
- `SettingsScreen.kt` owns the scaffold and section ordering. In `SettingsComponents.kt`, switches and external-link indicators share a centered trailing slot. Dropdowns anchor to the row’s end, independent of tap position.
- `PanicButtonColorDialog.kt` keeps hue, saturation, brightness and opacity local to the dialog. Presets preserve opacity. Only OK saves the previewed color.
- `settings/sections/*.kt` holds one composable file per preference category.
- `SettingsState.kt` groups `SettingsUiState` into section-specific sub-states; `SettingsActions.kt` mirrors that with section action bundles.
- Business logic for settings is in `SettingsViewModel.kt`, which derives `SettingsUiState` from repository and `Hider` flows. Actions persist settings through repositories.

## Preference Categories

Settings sections are defined in `settings/sections/`:
- Workmode, XHide, Privacy, Quick Hide, [Automation](quick-hide.md#actionreceiver-intent-api), Appearance, Update, About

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
`disableSecurityWhenUnhidden` is set and aggregate state is `VISIBLE` (some app or folder is visible, or nothing is managed). The bypass does not apply during processing.

**Re-arm timing (`LockTrigger`, persisted as `lockTrigger`, default `SCREEN_OFF`):**
- `APP_BACKGROUND` — `ProcessLifecycleOwner` `ON_STOP` observer in `AmarokApplication` (covers screen-off too).
- `SCREEN_OFF` — `ScreenStatusReceiver` on `ACTION_SCREEN_OFF`.
- `ON_REOPEN` — no runtime trigger; relies on the cold-start default.

`SecurityUtil.onTrigger(trigger, settingsRepo)` calls `lockAndDisguise()` only when the trigger
matches the configured `lockTrigger`. UI is the "Lock Amarok" dropdown in `PrivacySection`.

### Calendar

`CalendarActivity` applies screenshot and Recents settings even on reminder launches. See [calendar privacy](user/faq.md#who-can-see-my-calendar-events).

- `CalendarRepository` stores events and pending occurrences in DataStore under `noBackupFilesDir`, without Android calendar access or sync.
- Timed events use local wall time and end the same day. Changes affect the whole series. Monthly and yearly repeats skip nonexistent dates.
- One inexact alarm covers the next reminder, relative to event start (09:00 for all-day events). Saving schedules only future reminders. After downtime, each series can deliver its latest pending reminder if less than a day overdue. Notifications skipped for lack of permission aren’t replayed.

### Hiding the launcher icon

The test closes Amarok with `finishAndRemoveTask()`. Only background dialer launches without an existing task qualify: Android can queue a blocked launch in an existing task. The first resume must match within five seconds and not come from history.

`DialerLaunchState` survives rotation during authentication. After unlock, `MainActivity` records verification in `noBackupFilesDir` and offers Settings on first success if hiding is off. Hiding requires separate ten-second confirmation. `SettingsViewModel` rechecks verification, saves hiding and clears disguise atomically, then disables both aliases.

## XHide (`docs/xhide.md`)

Optional companion app + libxposed module for PackageManager query filtering.

- Main app: AIDL client; pushes hidden-app snapshots and reads status.
- Module app: AIDL service; writes snapshots to remote prefs and relays hook status.
- system_server hooks: filter PackageManager results and inject the status sentinel.

## Quick Hide

[Quick Hide triggers](quick-hide.md) share `Hider.processAll`. The delayed screen-off worker can reverse an active reveal.
