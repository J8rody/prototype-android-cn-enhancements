# Prototype Android Chinese Enhancements

[简体中文](README.md) · [Download v0.67](https://github.com/J8rody/prototype-android-cn-enhancements/releases/tag/v0.67) · [Build guide](BUILDING.en.md) · [Testing](TESTING.en.md)

**Obtain the game files from a lawful source yourself.** This project does not supply the complete PC game, the commercial Lossless Scaling DLL, or signing private keys. Chinese launcher UI does not mean that the APK includes a complete Chinese game-data translation: in-game text depends on your own game files.

This Android launcher and touch-control enhancement project is based on [VinTeRuS/proto-re](https://github.com/VinTeRuS/proto-re). The accepted milestone is **v0.67** (versionCode 67), retaining the earlier touch, launcher, graphics, audio and cheat work. The final additions are **editable settings-gear position/size and custom names for key combinations**. The application UI targets Chinese users; this English document is a project guide, not a claim of a fully English-localized launcher.

Original port/source: **VinTeRuS**. Integration and enhancements: **B站-风流倜傥你杰森**. [About and support](https://space.bilibili.com/1927576).

## Relationship to upstream v0.3.0

This branch continues from upstream commit `47bfe9be6064e8b311ac95a70d44e6260f13c0c1`. **It has not been rebased onto upstream v0.3.0.** The version numbers are independent.

Upstream [v0.3.0](https://github.com/VinTeRuS/proto-re/releases/tag/v0.3.0), published on November 26, 2026, already includes Bink video/audio, its documented SD-card game-directory support, and controller haptic initialization fixes. This branch's earlier independent Bink integration is not an assertion that upstream lacks these features. See [the comparison](docs/UPSTREAM_COMPARISON.md).

## Features

| Area | Enhancements |
| --- | --- |
| Launcher and files | Startup management page with an optional skip setting; existing game-directory selection; ZIP/7z/RAR game imports with Prototype folder detection, progress, conflict protection and a simpler destination |
| Drivers and saves | Import your own graphics driver, including supported archives; restore the system driver; save import/export and MT file access integration |
| Touch camera | Hold and drag sprint, target, grab, special, attack or jump to move the camera; motion threshold, persistent finger ownership, and empty-area camera priority for three-finger play |
| Layout and buttons | Editable positions/sizes, including the settings gear; original-HUD-inspired button art and press scaling; movement stick remains usable when its appearance is hidden |
| Custom keys | Relevant keyboard keys and left/right mouse buttons; simultaneous chords or ordered sequences; game/menu/always visibility; custom names, add/delete, and drag-camera support |
| Assistance | Dedicated edge-sprint toggle, 50–200% threshold, optional haptics and strength preview; recenter-camera button and automatic recentering |
| Menus and immersion | Android Back mapped to Esc; touch clicking and scrolling in pause menus; action controls hidden during detected menus, loading, Bink and real-time cinematics; specific tutorial grab/special prompts handled separately |
| UI | Chinese tabbed settings with the same tablet-style two-column layout on phones/tablets; 0–5 second touch-idle fade including gear/mode controls; controller input does not wake touch overlays; optional mode-button hiding and intro-logo skipping |
| Graphics and audio | LSFG frame-generation settings and user-supplied Lossless.dll import; gamma 50–300; low-latency audio options; upper-left/upper-right radar and adjacent status HUD |
| Cheats | Separate tab; continuous-healing invulnerability, evolution points, skill/event/Web of Intrigue unlocks and mission completion; game timescale and separate movement/attack/jump/wall-jump/glide/fall controls; unlimited ammo, one-hit kills and no-cost devastators |

**Radar placement automatically patches `art.rcf` in the selected game directory.** Back up that file before changing it; also back up saves before using cheats. If haptics do not work, try disabling the device's vibration-redirection option. LSFG requires a compatible DLL you lawfully own and import yourself; performance varies by hardware and driver.

## Installation

1. Download `prototype-android-cn-v0.67.apk` from [Releases](https://github.com/J8rody/prototype-android-cn-enhancements/releases). Use an ARM64 Android device with a compatible Vulkan 1.3 driver.
2. An installed build with this project's same signing certificate can be updated in place. Different certificates cannot be updated over one another; export saves before considering an uninstall.
3. Select your prepared Prototype folder or import your ZIP/7z/RAR game archive. Prefer short local paths without Chinese characters.
4. Try the default system driver first, or select a driver known to work on your device. Start the game once file checks pass.
5. Open settings using the small gear; edit controls in the touch tab. If startup-page skipping is enabled, the in-game launcher settings provide a route back to management.

The usual external app directory is `Android/data/com.protore.game/files/`. Check the management page for the active game location. The save root is `native_c/Users/Player/Documents/` under the app directory. Prefer built-in save import/export when Android restricts your file manager.

## Fixes and limitations

- Retains fixes for several Bink end/skip crash paths, audio/video playback and related memory-pool work.
- Addresses stuck touch input, multi-finger camera conflicts, unusable hidden sticks, crowded/duplicate settings, deeply nested imports and scroll-position loss when rechecking files.
- Startup recovery handles specific stale failure-marker and graphics-allocation cases. It does **not** resolve every black screen.
- Gamma 150 reportedly corrects abnormal color on some Redmi devices; this is not a universal MediaTek driver fix.
- Scene flicker/black frames on some newer Adreno devices remain unresolved. Vulkan 1.1/1.2 support is not implied.
- Automatic overlay visibility uses implemented engine-state checks and specific prompts, not universal scene recognition. Cheats can depend on mission/game state.
- Source regression and APK packaging checks passed, and the maintainer accepted the milestone through hands-on use. Not every device, driver or mission was tested.

## Developer materials

[Build guide](BUILDING.en.md) · [Test scope](TESTING.en.md) · [Bilingual release notes](docs/RELEASE-v0.67.md) · [Third-party provenance](THIRD_PARTY_NOTICES.md) · [Binary provenance status](docs/BINARY_DISTRIBUTION.md) · [APK/library hashes](provenance/release-v0.67.json).

The maintained milestone source is in `android/`, `src/`, `tools/` and `re/`, with native patches in `patches/`. Old root-level files such as `proto-re.patch` are historical artifacts and must not be applied over the current source. The verified build route recompiles launcher Java against the fixed v0.67 APK while retaining its native payload. A complete from-scratch rebuild of the native game engine is not claimed.

Original code and dependencies retain their respective licenses and attribution. This repository does not apply a single new license to all included material. See [LICENSE_NOTICE.md](LICENSE_NOTICE.md).
