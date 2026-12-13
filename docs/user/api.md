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
The Amarok API cannot be triggered by an Implicit Intent. Please use an Explicit Intent broadcast, which means you must specify Amarok as the receiver of this broadcast. For more details, see [Android Developer Documentation](https://developer.android.com/guide/components/intents-filters#ExampleExplicit).
:::

You can use ADB or automation tools like MacroDroid to broadcast intents to trigger hidings. Here are some examples.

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

Revealing apps and files may require unlocking Amarok.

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
