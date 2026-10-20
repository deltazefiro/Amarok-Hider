# Development notices

Outstanding issues encountered during [FAR-251](https://linear.app/farlands/issue/FAR-251/adopt-the-xhide-to-latest-libxposed), outside the libxposed upgrade scope:

- **XHide service access:** `XHideSyncService` is exported without a permission or caller authentication. Other apps can read status and submit protocol-compatible snapshots. See [XHide security boundary](xhide.md#security-boundary).
- **Localized XHide requirements:** multiple `app/src/main/res/values-*/strings.xml` translations of `x_hide_description` advertise API 93, but the module requires libxposed API 101.
