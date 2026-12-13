# Hide apps

Open **Settings → App hiding method**. Set up one method, then [select the apps to hide](#select-apps).

## Which mode should I use?

| Method | When to choose it | After a restart |
| --- | --- | --- |
| [Root](#root-mode) | Your device is rooted. | No reactivation needed. |
| [Dhizuku](#dhizuku-mode) | You can set up a device owner without root. | Stays active. |
| [Shizuku](#shizuku-mode) | You want a simpler setup without root. | Start Shizuku again. |

## Root mode

> Hides apps by executing `su` commands. Requires a rooted device.

1. Ensure your device is rooted.
2. In Amarok, select **Root** mode.
3. Grant root access via your Root Manager (e.g., Magisk) when prompted.

## Dhizuku Mode

> [Dhizuku](https://github.com/iamr0s/Dhizuku) shares Device Owner permissions. It does not require root and **survives reboots**.

1. Install [Dhizuku](https://github.com/iamr0s/Dhizuku/releases) on your device.
2. Follow the [Dhizuku Setup Guide](https://github.com/iamr0s/Dhizuku/discussions/19) to activate it. You may need a computer with [ADB](https://www.xda-developers.com/install-adb-windows-macos-linux/) installed, and you must log out of all accounts on your device.
3. In Amarok, select **Dhizuku** mode.
4. When prompted, authorize Amarok to use Dhizuku permissions.

## Shizuku Mode

> [Shizuku](https://shizuku.rikka.app/) shares ADB permissions with other apps. It must be **reactivated after every device restart**.

1. Install [Shizuku](https://shizuku.rikka.app/download/).
2. Follow the [Shizuku Setup Guide](https://shizuku.rikka.app/guide/setup/) to activate Shizuku.
3. In Amarok, select **Shizuku** mode.
4. When prompted, authorize Amarok to use Shizuku permissions.
5. After every device restart, you need to reactivate Shizuku.

## Select apps

:::warning
Hiding system apps may prevent your device from starting. Hiding a root manager can cut off root access.
:::

1. Open **Apps** and tap the pencil icon.
2. Select the apps you want to manage and return to **Apps**.
3. Tap **Hide** and check your launcher. Tap **Reveal** to bring the apps back.

If an app doesn’t return, check the [recovery steps](faq.md#apps) before reinstalling Amarok.

## Common errors

### Root mode

If Amarok can’t get root access, check its permissions in your root manager.

### Shizuku mode

- **Can’t connect:** Check that Shizuku or Sui is running. Restart Shizuku after rebooting your device.
- **Version too old:** Update Shizuku to version 11 or later.
- **Permission denied:** Allow Amarok to use Shizuku.
- **Can’t access IPackageManager:** [Report the problem](https://github.com/deltazefiro/Amarok-Hider/issues) with your device model and Android version.

### Dhizuku mode

- **Can’t connect:** Check that Dhizuku is installed and active. Use version 5 or later.
- **Permission denied:** Allow Amarok to use Dhizuku.
- **Package access failed (DELEGATION_PACKAGE_ACCESS):** Try activating Dhizuku again.
- **Amarok crashes on startup:** If you’re using a version older than v0.10.0-beta1, [update Amarok](download.md).
