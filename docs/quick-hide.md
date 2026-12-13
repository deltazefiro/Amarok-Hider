# Quick Hide

Quick Hide triggers call `Hider.processAll` for all managed apps and folders.
See [Hiding Management](overview.md#hiding-management) for how targets are selected.

| Trigger | Entry point | Action |
|---------|-------------|--------|
| Floating panic button | `QuickHideService` | Hide |
| Quick Hide notification | `LocalActionReceiver` | Hide |
| Quick Settings tile | `QSTileService` | Toggle |
| Home-screen widget | `LocalActionReceiver` | Toggle |
| Intent API | `ActionReceiver` | Hide, Reveal, Toggle |
| Screen off | `ScreenStatusReceiver` → `AutoHideUtil` | Delayed Hide |

## ActionReceiver (Intent API)

In **Settings → Automation → Intent API**, copy the ADB example for the installed build.
The API defaults to enabled. Disabling it blocks external actions, including direct widget
broadcasts, but not local taps. With **Require API key** enabled, send a string extra named
`api_key`. Copied commands include the key; add `--es api_key YOUR_KEY` to the examples below.

These examples target the FOSS alpha build. Other builds use the same actions but different
package names after `-p`.

```sh
adb shell am broadcast -a deltazero.amarok.HIDE -p deltazero.amarok.alpha.foss
adb shell am broadcast -a deltazero.amarok.UNHIDE -p deltazero.amarok.alpha.foss
adb shell am broadcast -a deltazero.amarok.TOGGLE -p deltazero.amarok.alpha.foss
```

Toggle hides if anything is visible and reveals otherwise. Amarok ignores broadcasts while
processing. Reveal (including via Toggle) goes through the normal unlock check. Broadcast
delivery does not confirm that processing has finished.

## Shell commands

In **Settings → Automation → Shell commands**, add a command and select a trigger.
Multiple commands can share a trigger. Tap a command to edit it.

- **Item:** once per app or folder Amarok records as hidden or revealed.
- **Action:** once per completed Hide or Reveal that changed something. Hiding ten visible apps
  fires ten app-hidden events and one Hide completion, even if folders were hidden too.
- **State:** once when processing settles in a different state: Hidden (all), Partial (some),
  or Visible (none). Editing the managed list alone does not fire commands.

Any app can send broadcasts. Only allow external broadcasts for commands you trust other apps
to trigger. Commands run in the background with Amarok’s normal permissions. On rooted devices,
you can use `su -c` subject to root manager approval.

## Dispatch and execution

The exported `ActionReceiver` and direct broadcasts to `ToggleWidget` are always external.
Widget and notification taps use immutable PendingIntents to the nonexported
`LocalActionReceiver`. Both paths ignore requests during processing and preserve the source
through `SecurityAuthForQSActivity`. Broadcast extras never supply commands or permissions.

`HiderController` counts hidden-set changes in the DataStore edit, not from strategy callbacks.
These are [recorded outcomes](overview.md#hiding-management), not independent checks on the device.
Joining existing work does not duplicate its events. Reversing a batch cancels its completion
event, but changes already committed still count toward the settled state.
`CommandAutomation` compares committed snapshots at the start and end of overlapping operations,
including managed-list changes. Intermediate states do not count. If any contributing change
was external, the settled event requires opt-in too.

Execution is best-effort in the app process. Up to four `/system/bin/sh -c` shells run concurrently
with a 60-second timeout per shell. Output is discarded. Neither the UI nor hiding waits for them.

## Service and overlay

After loading settings and initializing `Hider`, `AmarokApplication` starts the Quick Hide
controller, tile and widget observers, then registers the screen-status receiver.

`QuickHideController` starts the foreground service when Quick Hide is enabled, at least one
item is managed and the state is not Hidden. It checks notification permission and handles
background start restrictions. It debounces changes for 150 ms, tracks pending starts and
service liveness, and reconciles on destruction and foreground return.

`QuickHideService` reuses one EasyWindow overlay, rendering the controller’s `panicButtonState`.
It disables the button if overlay permission is missing, displays red while processing and
persists drag position in settings. Service destruction removes the overlay.

## Tile and widget

The tile and widget ignore taps during processing and check the lock before revealing.
`QSTileService` requests re-listening when visibility or `invertTileColor` changes.
`ToggleWidget` updates the icons and processing spinner from `Hider.stateLiveData`.

## Auto-hide on screen off

`ScreenStatusReceiver` calls `SecurityUtil.onTrigger(SCREEN_OFF, …)` and schedules auto-hide
when enabled and not already Hidden. `AutoHideUtil` replaces the unique WorkManager request
with a delay of `autoHideDelay` minutes. Screen-on cancels the request unless already running.
Unlike tile and widget taps, the worker calls `Hider.processAll` without a processing guard,
so it can reverse an active reveal.
