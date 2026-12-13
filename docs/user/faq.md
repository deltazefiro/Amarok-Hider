# FAQ

## How do I reopen Amarok after hiding its icon?

Enter `*#*#262765#*#*` in the Phone app. Amarok should open when you type the last star. You don’t need to place a call.

If the icon is still visible but opens Android’s **App info** instead, the launcher may not have refreshed. Restarting your phone usually removes the leftover icon.

## Why do hiding and unhiding apps cause their icons to reorder on the launcher?

Amarok implements hiding by disabling apps. From the perspective of the launcher, it appears as if the hidden app has been uninstalled. Unless we hack the launcher, there is not much we can do about it.

Hooking the launcher would be a significant undertaking, as there are hundreds of launchers available in the market, and moreover it would also require root.

## Why I can still see hidden files or images in some apps?

With [NoMedia](hidefile.md#choose-a-method), files remain visible in file managers. A gallery may also show cached images. Try restarting the gallery or your phone.

## How can I recover hidden items?

Before uninstalling Amarok or clearing its data, reveal everything and check that you can open the files and apps. If Reveal fails, check that the original hiding method is active and has the permissions it needs.

:::warning
**Settings → About → Force reveal** reverses active hides and tries to reveal every managed item, even those not recorded as hidden. It can corrupt files, so back them up first. It cannot restore records lost during a reinstall.
:::

[Reinstalling Amarok](download.md) and adding the same items again does not restore its record of what was hidden. Reveal may skip those items.

### Apps

Check the app's entry in Android's **Settings → Apps**. If the app is disabled, choose **Enable**. If it is hidden from the package list, enabling it alone may not be enough.

### Files

- **NoMedia:** Show hidden files in a file manager. Remove the `.nomedia` file from the selected folder only if Amarok created it. The gallery may take time to rescan.
- **Obfuscation:** Keep the original names and directory structure of the hidden files. The encoded names tell Amarok how to restore them. Do not rename files or edit their headers.
- **Chmod:** Restoring access requires root. Do not apply a blanket permission change to shared storage.

If you still need help, [report the issue](https://github.com/deltazefiro/Amarok-Hider/issues) with your Amarok version, Android version, and hiding method. Do not attach private files.
