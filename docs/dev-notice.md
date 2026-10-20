# Development notices

Outstanding issues encountered during [FAR-251](https://linear.app/farlands/issue/FAR-251/adopt-the-xhide-to-latest-libxposed), outside the libxposed upgrade scope:

- **XHide service access:** `XHideSyncService` is exported without a permission or caller authentication. Other apps can read status and submit protocol-compatible snapshots. See [XHide security boundary](xhide.md#security-boundary).
- **Localized XHide requirements:** multiple `app/src/main/res/values-*/strings.xml` translations of `x_hide_description` advertise API 93, but the module requires libxposed API 101.

Observed during [FAR-252](https://linear.app/farlands/issue/FAR-252/improve-app-icon-performance), outside icon-loading scope:

- **Localized update descriptions:** several `app/src/main/res/values-*/strings.xml` translations of `update_description` use multiple unnumbered substitutions. AAPT warns during `assembleFossDebug`.
- **Update check:** the emulator smoke run received HTTP 403 from the update endpoint. The network/server cause was not diagnosed; icon loading and navigation remained functional.

Observed during [FAR-253](https://linear.app/farlands/issue/FAR-253), outside dashboard-hardening scope:

- **Dashboard localization:** reveal headlines and the weekly-rate strings/plurals exist only in `values/strings.xml`; other locales fall back to English, with locale-aware rate numbers.
- **Reveal frequency:** “~n times per week” counts distinct reveal days in the last 30 days, not individual actions. Multiple reveals on the same day count once.
