# Development notices

Outstanding issues encountered during [FAR-251](https://linear.app/farlands/issue/FAR-251/adopt-the-xhide-to-latest-libxposed), outside the libxposed upgrade scope:

- **XHide service access:** `XHideSyncService` is exported without a permission or caller authentication. Other apps can read status and submit protocol-compatible snapshots. See [XHide security boundary](xhide.md#security-boundary).
- **Localized XHide requirements:** multiple `app/src/main/res/values-*/strings.xml` translations of `x_hide_description` advertise API 93, but the module requires libxposed API 101.

Observed during [FAR-252](https://linear.app/farlands/issue/FAR-252/improve-app-icon-performance), outside icon-loading scope:

- **Localized update descriptions:** several `app/src/main/res/values-*/strings.xml` translations of `update_description` use multiple unnumbered substitutions. AAPT warns during `assembleFossDebug`.
- **Update check:** the emulator smoke run received HTTP 403 from the update endpoint. The network/server cause was not diagnosed; icon loading and navigation remained functional.

- [Dashboard localization](https://linear.app/farlands/issue/FAR-497): History and the dashboard plurals fall back to English in other locales. The weekly rate uses locale-aware numbers.
