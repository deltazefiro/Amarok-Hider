# API

Amarok provides a quick hide API. You can trigger Amarok by sending Intent Broadcasts.

:::tip Intent API

- Package: the [installed app ID](#shell-adb)
- Class: `deltazero.amarok.receivers.ActionReceiver`
- Action:
  - `deltazero.amarok.HIDE` (hide)
  - `deltazero.amarok.UNHIDE` (unhide)
  - `deltazero.amarok.TOGGLE` (flip state) <Badge text="Since v0.10.0" />
:::

:::warning
Target the installed Amarok package (`-p` in copied ADB commands) or the `ActionReceiver` component (`-n` in the examples below). Untargeted broadcasts are not supported.
:::

You can use ADB or automation tools like MacroDroid to broadcast intents to trigger hidings. Here are some examples.

## Access settings

Open **Settings → Automation → Intent API**. The API is on by default. Turn it off to ignore external broadcasts without disabling Amarok’s own widget or notification controls.

With **Require API key** off, any app can send requests. Turn it on to generate a key. Use **Copy key** to configure a trusted automation app with a string extra named `api_key`. For ADB, append `--es api_key YOUR_KEY` to each example below. Commands copied from Amarok already include the key. Keep them private.

**Reset key** invalidates the old key. Update your automations afterwards. Turning the API off preserves the key; turning off the key requirement removes it.

Actions apply to all managed items. Amarok ignores requests during processing. Toggle hides everything if any item is visible and reveals everything otherwise. Shell commands only run for external requests if you allow them on the individual command.

Reveal follows Amarok’s app lock settings. With **Skip lock when items are visible** on, Reveal can show hidden items without an unlock prompt if any managed item is already visible.

## Shell (ADB)

Run `adb shell pm list packages deltazero.amarok` and use the installed Amarok package name without the `package:` prefix. Stable builds use `deltazero.amarok`, `deltazero.amarok.foss` (FOSS), or `deltazero.amarok.app` (Play Store). Alpha builds insert `.alpha` after `amarok`, for example `deltazero.amarok.alpha.foss`.

```bash
# Set this to your installed package
APP_ID=deltazero.amarok.foss
# Hide
adb shell am broadcast -a deltazero.amarok.HIDE -n ${APP_ID}/deltazero.amarok.receivers.ActionReceiver
# Unhide
adb shell am broadcast -a deltazero.amarok.UNHIDE -n ${APP_ID}/deltazero.amarok.receivers.ActionReceiver
```

## MacroDroid

Choose **Send Intent** and target a **Broadcast Receiver**. Set the package to your installed app ID, the class to `deltazero.amarok.receivers.ActionReceiver`, and the action to `deltazero.amarok.HIDE`, `deltazero.amarok.UNHIDE`, or `deltazero.amarok.TOGGLE`.

## Tasker

```json
{"target":"Broadcast Receiver","action":"deltazero.amarok.HIDE","package":"<APP_ID>","class":"deltazero.amarok.receivers.ActionReceiver"}
```

Please replace `<APP_ID>` with the package name of Amarok.

Refer to [joaoapps.com](https://joaoapps.com/autoshare/intentbuilder/) for usage.

## Java

You can use the following Java code in your application to trigger stealth.

```java
Intent intent = new Intent("deltazero.amarok.HIDE");
intent.setClassName(amarokApplicationID, "deltazero.amarok.receivers.ActionReceiver");
sendBroadcast(intent);
```

Where `amarokApplicationID` is the package name of Amarok.
