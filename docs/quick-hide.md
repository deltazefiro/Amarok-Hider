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

See the [Intent API guide](user/api.md) for setup and ADB examples. External requests must pass
the API access check before they can trigger an action. Shell commands also require per-command
opt-in for external requests. Local widget and notification taps bypass the API check.
Broadcast delivery does not confirm completion.

## Shell commands

In **Settings → Automation → Shell commands**, add a command and select a trigger.
Multiple commands can share a trigger. Tap a command to edit it.

- **Item:** once per app or folder Amarok records as hidden or revealed.
- **Action:** once per completed Hide or Reveal that changed something. Hiding ten visible apps
  fires ten app-hidden events and one Hide completion, even if folders were hidden too.
- **State:** once when processing settles in a different state: Hidden (all), Partial (some),
  or Visible (none). Editing the managed list alone does not fire commands.

Enable external broadcasts only if you trust every app with API access to trigger the command.
Commands run in the background with Amarok’s normal permissions. On rooted devices, you can
use `su -c` subject to root manager approval.

## Dispatch and execution

On cold start, `AmarokApplication` waits for settings and the managed and hidden sets for both
apps and folders before initializing `Hider`. This lets the first broadcast use persisted values
for the API check, Toggle direction and unlock check.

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
