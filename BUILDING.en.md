# Building and source scope

[简体中文](BUILDING.md)

This milestone provides maintained Android Java, native compatibility code, reverse-engineering tools and patches. The verified launcher route uses the released v0.67 APK as a fixed native base and recompiles the main DEX. It is not a complete from-scratch PC engine build, and byte-identical APK reproduction is not claimed.

## Launcher rebuild

Use Windows PowerShell, JDK 17, Python 3, Android SDK Build Tools 36.1.0 and platform android-36.1. Obtain the matching release APK and supply your own signing key and separate password file. The release private key is not published.

    python scripts/restore_assets.py
    powershell -File scripts/build_launcher.ps1 -BaseApk C:/inputs/prototype-android-cn-v0.67.apk -KeystorePath C:/private/release.p12 -SigningPasswordFile C:/private/password.txt -JavaHome C:/jdk-17 -OutputApk C:/out/prototype-local.apk

Adjust SdkRoot, BuildToolsVersion, Platform, PythonExecutable and SigningKeyAlias as needed. The script checks the base APK hash, builds the main DEX, preserves classes2.dex/resources/native libraries, aligns/signs the output and checks payload preservation. MT Provider Java is excluded from the main DEX to avoid duplicating the existing classes2.dex.

An APK signed with another key cannot update an installation signed with this project's key. Export saves first. JVM test doubles are never packaged into the app.

## Native material

- src/native/: current Bink, UI mode/prompt, cheat and compatibility code.
- android/patches/: FAudio latency/pacing and SDL audio changes.
- patches/dxvk-v0.67-against-android-baseline.patch: current delta against the recorded local Android DXVK baseline. See SOURCE_PROVENANCE.json; old root dxvk-lsfg.patch remains a historical baseline reference. Do not assume the delta applies directly to unmodified vanilla DXVK.
- android/build_archive_import.ps1: independent libarchive/liblzma import bridge. Obtain, hash-check and unpack sources identified in third_party/archive-import/DEPENDENCIES.json yourself.
- third_party/SDL2/: pinned Android Java sources. See licenses/ for notices. Icons are stored losslessly as .png.base64; restore_assets.py reconstructs them.

A full engine rebuild requires lawfully obtained game inputs, native toolchains and dependencies. Generated game-engine C, original DLL/EXE/RCF/P3D/Bink data and commercial Lossless.dll are excluded. Old root prepare_workspace.py/build_proto_re_chinese.ps1 files document an earlier pipeline, not the current recommended build route.
