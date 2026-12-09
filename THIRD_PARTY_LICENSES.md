# Third-party licenses

OpenBook is distributed under **GNU AGPL-3.0** because it links MuPDF. The full
AGPL text is in `LICENSE`. This file lists the direct dependencies and the
obligations that apply to distributed binaries.

| Component | Version | License | Use |
| --- | --- | --- | --- |
| MuPDF / `com.artifex.mupdf:fitz` | 1.28.5 | AGPL-3.0 (Artifex) | Open and render PDF pages; JNI native libraries. |
| Noto Sans Regular/Bold | bundled | SIL Open Font License 1.1 | Text boxes and rasterized text in exports. |
| AndroidX Core / Activity / Lifecycle | per Gradle catalog | Apache-2.0 | Android platform integration, FileProvider, Compose host. |
| Jetpack Compose / Material 3 | Compose BOM 2024.12.01 | Apache-2.0 | Compose UI and theme. |
| Kotlin / Kotlin Coroutines / Serialization | 2.1.0 / 1.9.0 / 1.7.3 | Apache-2.0 | Language, local async and JSON/package formats. |
| Android Gradle Plugin / Gradle | 8.7.3 / 8.11.1 | Apache-2.0 | Build only. |
| JUnit 4 / AndroidX Test / Espresso | per catalog | EPL-1.0 or Apache-2.0 | Tests only, not shipped. |

## Distribution obligations

1. Ship `LICENSE` and this notice with every APK/AAB or provide them from the
   About screen and the source offer.
2. Provide the corresponding source for OpenBook, including modifications, under
   AGPL-3.0. The About screen points to
   `https://github.com/MaxiGP0/OpenBook`.
3. Preserve the MuPDF/Artifex notice and AGPL terms for the native PDF library.
4. Keep the Noto Sans OFL license text at
   `app/src/main/assets/licenses/OFL-NotoSans.txt`.
5. Do not add proprietary network, analytics, account or crash SDKs without a
   new license review.

## Network and storage

The manifest requests no `INTERNET` permission. Backups are unencrypted ZIP
archives created only on user request; sharing a backup exposes all notebook
content. Export files and diagnostics bundles are shared through a scoped
`FileProvider` with temporary read grants.
