# Privacy Policy

Amarok is a free, open-source Android app. The [build you install](download.md) determines which reporting services it includes. **All builds check GitHub for updates by default**, including FOSS.

We use personal information to provide and improve Amarok. We do not use or share it except as described in this policy. No method of storage or transmission is completely secure.

## Data on your device

Amarok reads the installed app list and accesses the folders you select to hide and reveal items. It stores your selections, their recorded visibility, activity history and settings on your device. Hiding files does not encrypt them.

If you install the optional XHide companion, Amarok shares the package names of hidden apps, the XHide setting and Amarok’s package and version information with it on the same device. The list is sent even when the setting is off.

Calendar events and reminders are stored locally, outside Android’s calendar and backups. Anyone who can open the calendar disguise can see the events before unlocking Amarok. Android may back up other app data depending on your device settings.

## Reporting by build

| Build | Microsoft App Center components started by Amarok | Your controls |
| --- | --- | --- |
| FOSS (`-foss.apk`) | None | No App Center data collection. |
| Play Store (`-playstore.apk`) | Crash reporting only | The reporting switch is unavailable in this build. |
| App Center (APK without a build suffix) | Usage analytics, crash reporting and update distribution | Turn off **Settings → About → Usage data and crash reports** and restart Amarok to disable both types of reporting. Update checks are separate. |

These components may send session times, app and Android versions, device model, installation identifiers and crash details such as stack traces to Microsoft. The developers use reports to understand usage and diagnose failures. The table describes the software included in the app, not whether Microsoft still accepts reports. See the [Microsoft Privacy Statement](https://privacy.microsoft.com/en-us/privacystatement).

## Update checks and links

When automatic checks are on or you select **Check for updates**, Amarok requests the public release list from GitHub and compares versions on your device. The request does not include your files or list of hidden apps. GitHub receives your IP address and standard request headers. See the [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

Turn off **Settings → Update → Check automatically** to stop startup checks. You can still check manually. The App Center build also configures Microsoft’s update component according to this setting at startup.

External links open in another app. The sites you visit have their own privacy and cookie policies.

## Children’s privacy

Amarok is not directed at children under 13. We do not knowingly collect their personal information. If we learn that a child under 13 has provided us with personal information, we will promptly delete it from our servers. Please contact us if you believe this has happened.

## Changes and contact

This policy took effect on 16 July 2023. We publish changes on this page. For privacy questions or requests, contact [deltazefiro@gmail.com](mailto:deltazefiro@gmail.com).
