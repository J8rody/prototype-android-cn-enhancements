# v0.67 validation scope

[简体中文](TESTING.md)

Run the published source regressions with:

    powershell -File android/tests/run_touch_tests.ps1 -JavaHome C:/jdk-17 -OutputDirectory C:/out/protore-tests

The 34 JVM groups cover input release, multi-finger camera routing, automatic modes, menu scroll, recentering, idle fading, settings layouts, custom keys/sequences, imports, radar, cheats and startup recovery. Gear/name coverage adds 118 assertions. Android/Canvas/input recording doubles are used; these do not establish real GPU rendering, Android keyboard behavior or universal device compatibility.

The original delivery passed v2/v3 signature, DEX, alignment and installation-layout checks. Only AndroidManifest.xml and classes.dex differ from v0.66; all 24 native libraries are unchanged. The maintainer accepted v0.67 through hands-on use. See provenance/release-v0.67.json for actual APK and library hashes.

Publication does not replace the accepted APK or install it on a device. Unknown GPU flicker or untested mission states must not be described as fixed.
