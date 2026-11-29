# Third-Party Notices

## MTDataFilesProvider

- Upstream: https://github.com/L-JINBIN/MTDataFilesProvider
- The provider DEX originated in an existing local Tomb Raider integration sample (SHA-256 `767fa9f43e5f596e8cf048ff94229e4fc34eb268a8b714af298c46e25f614f56`). It contains `MTDataFilesProvider` and `MTDataFilesWakeUpActivity` and is preserved as `classes2.dex`. This records the integration's provenance, not an official reproducible upstream build.
- No APKVISION native signature binding is included; that binding belongs to the protected Tomb Raider package, not this application.
- The upstream repository and the local sample do not establish redistribution terms. This integration is for local testing; obtain explicit redistribution permission or a license from the author before publishing an APK or source bundle that includes these classes.

The provider intentionally exposes this app's private files through Android's document-provider flow so MT Manager can access them after the user adds the app as local storage.

## Archive import (v0.63)

- libarchive 3.8.11: https://github.com/libarchive/libarchive/tree/v3.8.11 — BSD and the source-file notices in its COPYING file.
- liblzma 5.8.4: https://github.com/tukaani-project/xz/tree/v5.8.4 — BSD Zero Clause (0BSD).
- Android's platform zlib is used through the Android stable native API.
- The new libprotoarchive.so is an isolated read-only decoder used for 7z/RAR imports. The launcher controls all destination writes, quotas and game-directory selection.
- Full component notices are in third_party/archive-import-notices.txt and in the APK at assets/licenses/archive-import.txt.
- The researched libarchive-android AAR, temporary host-test bridge and Windows system decoder are not packaged in the APK.
