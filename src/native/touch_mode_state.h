// The guest image is loaded once and remains mapped until process exit (loader.cpp/main.cpp).
#pragma once
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <sys/uio.h>
#include <unistd.h>

namespace touch_mode {
constexpr int kUnknown = -1, kMenu = 0, kGame = 1, kActionPrompt = 2;
constexpr uint32_t kImageBase = 0x7c000000u, kImageLimit = 0x7e000000u;
constexpr uint32_t kSetter = 0x7c85fc10u, kFrontendFlag = 0x7d315999u;
constexpr uint32_t kCursorGetter = 0x7c881290u, kCursorFlag = 0x7d316c97u;
constexpr uint32_t kFmvGetter = 0x7c82f530u, kFmvReadyFlag = 0x7d30d3e5u, kFmvHandle = 0x7d30d3f8u;
constexpr uint32_t kFrontendRootGetter = 0x7c4b0a00u, kFrontendRoot = 0x7d26caf0u;
constexpr uint32_t kLoadingGetter = 0x7c4aa800u, kLoadingOwner = 0x7c4b425au;
constexpr uint32_t kFrontendVtable = 0x7ce0f478u, kLoadingOffset = 0xc6u;
constexpr uintptr_t kGuestBase = 0x1000000000ull;
// Original 1085fc10, rebased by loader.cpp. Validate the owning instruction before trusting its data address.
constexpr uint8_t kSetterSignature[] = {0x8a,0x44,0x24,0x04,0x84,0xc0,0xa2,0x99,0x59,0x31,0x7d,0x0f,0x94,0xc0};
// fe_IsMouseVisible (original 10881290): mov al,[11316c97]; ret, after relocation.
constexpr uint8_t kCursorSignature[] = {0xa0,0x97,0x6c,0x31,0x7d,0xc3};
// fmv_IsPlaying (original 1082f530): checks initialized state and reads the live player under its mutex.
constexpr uint8_t kFmvSignature[] = {
    0x80,0x3d,0xe5,0xd3,0x30,0x7d,0x00,0x75,0x03,0x32,0xc0,0xc3,0x56,
    0x68,0xb0,0xd3,0x30,0x7d,0xe8,0x49,0xdd,0xe0,0xff
};
constexpr uint8_t kFrontendRootSignature[] = {0xa1,0xf0,0xca,0x26,0x7d,0xc3};
// fe_getIsLoadingSceenActive reads embedded loading controller +0x0e; its owner embeds it at +0xb8.
constexpr uint8_t kLoadingSignature[] = {0x8a,0x41,0x0e,0xc3};
constexpr uint8_t kLoadingOwnerSignature[] = {0x8d,0x8f,0xb8,0x00,0x00,0x00,0xe8,0x76,0xcd,0xb6,0xff};
constexpr uint32_t kHudOwner = 0x7c4b4265u, kHudGetter = 0x7c4c0ab0u, kHudVisibleGetter = 0x7c4c0440u;
constexpr uint32_t kLetterboxSetter = 0x7c4b0d10u, kControlGetter = 0x7c0b76d7u;
constexpr uint32_t kPlayerCount = 0x7d30d318u, kPlayerControlRoot = 0x7d30d31cu;
constexpr uint32_t kMinimapVtable = 0x7ce11734u, kHealthVtable = 0x7ce16218u;
// FEHud's fe_ButtonHintFrame callback reads its current ButtonHint object from +0x194 and passes it to this setter.
// The ButtonHint object stores -1 at +0x35c when no hint is active, or the current hint id (0..18).
constexpr uint32_t kButtonHintOwnerGetter = 0x7c4b1170u, kButtonHintSetter = 0x7c4cf240u;
constexpr uint32_t kButtonHintVtable = 0x7ce14e48u, kButtonHintObjectSize = 0x360u;
constexpr uint8_t kButtonHintOwnerSignature[] = {
    0x8b,0x89,0x94,0x01,0x00,0x00,0x85,0xc9,0x74,0x05,0xe9,0x8e,0x22,0xb6,0xff
};
constexpr uint8_t kButtonHintSetterSignature[] = {
    0x8b,0x44,0x24,0x04,0x53,0x55,0x56,0x8b,0xf1,0x39,0x86,0x5c,0x03,0x00,0x00,0x57
};
constexpr uint8_t kHudOwnerSignature[] = {0x8d,0x8f,0x80,0x01,0x00,0x00,0xe8,0x9c,0x5e,0xb8,0xff};
// GetEnabledHudElements: bit 1 is minimap (+4 base adjustment), bit 2 is health.
constexpr uint8_t kHudSignature[] = {0x56,0x8b,0xf1,0x80,0x7e,0x4c,0x00,0x75,0x05,0x83,0xc8,0xff,0x5e,0xc3,
    0x8b,0x0e,0x57,0x83,0xc1,0x04,0x33,0xff,0xe8,0x32,0xba,0xb6,0xff,0x84,0xc0,0x74,0x05,
    0xbf,0x01,0x00,0x00,0x00,0x8b,0x4e,0x04,0xe8,0x21,0xba,0xb6,0xff,0x84,0xc0,0x74,0x03,0x83,0xcf,0x02};
constexpr uint8_t kHudVisibleSignature[] = {0x8a,0x41,0x04,0xc3};
constexpr uint8_t kLetterboxSignature[] = {0x8a,0x44,0x24,0x04,0x84,0xc0,0x88,0x81,0x04,0x02,0x00,0x00};
constexpr uint8_t kControlSignature[] = {0x8b,0xc6,0x69,0xc0,0xe0,0x00,0x00,0x00,0x03,0x05,0x1c,0xd3,0x30,0x7d,0x5e,0xc3};
constexpr uint32_t kEffectsGetter = 0x7c817b00u, kEffectsRoot = 0x7d30ccd0u;
constexpr uint32_t kBarsOwner = 0x7c8bd200u, kBarsGetter = 0x7c8bcb40u;
constexpr uint32_t kBarsVisibleGetter = 0x7c8fd720u, kTweenGetter = 0x7c8fd140u;
constexpr uint8_t kEffectsSignature[] = {0xa1,0xd0,0xcc,0x30,0x7d,0xc3};
// The constructor stores a generic effect at context+0x2c and marks it as letterbox (+0x0d=1).
constexpr uint8_t kBarsOwnerSignature[] = {0x8b,0xc8,0xe8,0x49,0xff,0x03,0x00,0xeb,0x02,0x33,0xc0,
    0x89,0x46,0x2c,0xc6,0x40,0x0d,0x01};
constexpr uint8_t kBarsSignature[] = {0x8b,0x49,0x2c,0xe9,0xd8,0x0b,0x04,0x00};
// The engine's visibility query checks the current size (+0x24 tween), then opacity (+0x14 tween).
constexpr uint8_t kBarsVisibleSignature[] = {0x8b,0xd1,0x8d,0x4a,0x24,0xe8,0x16,0xfa,0xff,0xff,0xd9,0xee,
    0xd9,0xc0,0xd9,0xca,0xdf,0xea,0xdd,0xd9,0x9f,0xf6,0xc4,0x44,0x7b,0x18,0x8d,0x4a,0x14,
    0xe8,0xfe,0xf9,0xff,0xff,0xdf,0xe9,0xdd,0xd8,0x9f,0xf6,0xc4,0x44,0x7b,0x08,0xb8,0x01,
    0x00,0x00,0x00,0xc3,0xdd,0xd8,0x33,0xc0,0xc3};
constexpr uint8_t kTweenSignature[] = {0xd9,0x41,0x04,0xc3};
constexpr uint32_t kTransitionCtor = 0x7c4abc9cu, kTransitionActive = 0x7c3e8810u;
constexpr uint32_t kTransitionDispatch = 0x7c4ab006u, kTransitionModes = 0x7c4ab0d4u;
constexpr uint32_t kTransitionOffset = 0xb8u;
constexpr uint8_t kTransitionCtorSignature[] = {0xc7,0x06,0x02,0x00,0x00,0x00,0xc7,0x46,0x04,0x01,0x00,0x00,0x00};
// fe_getCustomBlackFadeActive returns true for phases 0 and 1; 2 is the inactive/outro phase.
constexpr uint8_t kTransitionActiveSignature[] = {0x8b,0x01,0x85,0xc0,0x74,0x08,0x83,0xf8,0x01,0x74,0x03,
    0x33,0xc0,0xc3,0xb8,0x01,0x00,0x00,0x00,0xc3};
constexpr uint8_t kTransitionDispatchSignature[] = {0x8d,0x43,0xff,0x83,0xf8,0x09,0x57,0x89,0x5e,0x04,0xbf,0x65,
    0x53,0xd9,0x7c,0x77,0x66,0xff,0x24,0x85,0xd4,0xb0,0x4a,0x7c};
// AS_GotoAndPlay modes 1..10: black, loading fade, four gameplay edge/scan effects,
// typing fade, typing ready, loading cycle, pause black fade.
constexpr uint8_t kTransitionModesSignature[] = {0x1e,0xb0,0x4a,0x7c,0x37,0xb0,0x4a,0x7c,0x5c,0xb0,0x4a,0x7c,
    0x63,0xb0,0x4a,0x7c,0x6a,0xb0,0x4a,0x7c,0x71,0xb0,0x4a,0x7c,0x4e,0xb0,0x4a,0x7c,
    0x55,0xb0,0x4a,0x7c,0x78,0xb0,0x4a,0x7c,0x25,0xb0,0x4a,0x7c};

struct UiSignals {
    int loading = -1, letterbox = -1, minimap = -1, health = -1, playerControl = -1, renderLetterbox = -1;
    float barsOpacity = -1, barsSize = -1;
    int transition = -1, transitionPhase = -1, transitionScreen = -1, streamWait = -1, queuedScreen = -1;
    int buttonHint = -1;
    uint32_t Key() const {
        return uint32_t(loading + 1) | uint32_t(letterbox + 1) << 2 | uint32_t(minimap + 1) << 4
                | uint32_t(health + 1) << 6 | uint32_t(playerControl + 1) << 8
                | uint32_t(renderLetterbox + 1) << 10 | uint32_t(transition + 1) << 12
                | uint32_t(transitionPhase + 1) << 16 | uint32_t(transitionScreen + 1) << 18
                | uint32_t(streamWait + 1) << 22 | uint32_t(queuedScreen + 1) << 24
                | uint32_t(buttonHint >= 0) << 28;
    }
};

// A dynamic guest object may have been freed or made PROT_NONE. Let the kernel reject the copy safely;
// checking /proc/maps then dereferencing would still race with an unmap. Only read this process.
inline bool SafeCopy(void* output, uintptr_t address, size_t size) {
    iovec local{output, size}, remote{reinterpret_cast<void*>(address), size};
    return process_vm_readv(getpid(), &local, 1, &remote, 1, 0) == static_cast<ssize_t>(size);
}

inline bool SafeSelfReadAvailable() {
    const uint32_t probe = 0x4c4f4144u;
    uint32_t copied = 0;
    return SafeCopy(&copied, reinterpret_cast<uintptr_t>(&probe), sizeof(probe)) && copied == probe;
}

inline bool IsGuestHeapRange(uint32_t address, size_t size) {
    return address >= 0x01000000u && !(address & 3u) && uint64_t(address) + size <= 0x80000000ull
            && !(address < kImageLimit && uint64_t(address) + size > kImageBase);
}

template <size_t Size>
inline bool Matches(uint32_t address, const uint8_t (&signature)[Size], uint32_t hi, uintptr_t guestBase) {
    return address >= kImageBase && uint64_t(address) + Size <= hi
            && std::memcmp(reinterpret_cast<const void*>(guestBase + address), signature, Size) == 0;
}

inline uint32_t U32(const uint8_t* data) {
    uint32_t value;
    std::memcpy(&value, data, sizeof(value));
    return value;
}

inline int ReadLoading(uint32_t hi, uintptr_t guestBase, UiSignals* observed = nullptr) {
    if (hi <= kFrontendRoot + sizeof(uint32_t) - 1
            || hi < kFrontendRootGetter + sizeof(kFrontendRootSignature)
            || hi < kLoadingGetter + sizeof(kLoadingSignature)
            || hi < kLoadingOwner + sizeof(kLoadingOwnerSignature)) return kUnknown;
    if (std::memcmp(reinterpret_cast<const void*>(guestBase + kFrontendRootGetter), kFrontendRootSignature,
                    sizeof(kFrontendRootSignature)) != 0
            || std::memcmp(reinterpret_cast<const void*>(guestBase + kLoadingGetter), kLoadingSignature,
                    sizeof(kLoadingSignature)) != 0
            || std::memcmp(reinterpret_cast<const void*>(guestBase + kLoadingOwner), kLoadingOwnerSignature,
                    sizeof(kLoadingOwnerSignature)) != 0) return kUnknown;
    const auto* rootSlot = reinterpret_cast<const uint32_t*>(guestBase + kFrontendRoot);
    const uint32_t root = __atomic_load_n(rootSlot, __ATOMIC_ACQUIRE);
    constexpr size_t snapshotSize = kLoadingOffset + 1;
    // Guest heaps are below 2 GiB and outside the engine's reserved image range (memory.cpp).
    if (!IsGuestHeapRange(root, snapshotSize)) return kUnknown;
    uint8_t snapshot[snapshotSize]{};
    if (!SafeCopy(snapshot, guestBase + root, sizeof(snapshot))
            || __atomic_load_n(rootSlot, __ATOMIC_ACQUIRE) != root) return kUnknown;
    uint32_t vtable = 0;
    std::memcpy(&vtable, snapshot, sizeof(vtable));
    if (vtable != kFrontendVtable || snapshot[kLoadingOffset] > 1) return kUnknown;
    if (observed) observed->loading = snapshot[kLoadingOffset];
    return snapshot[kLoadingOffset] == 1 ? kMenu : kGame;
}

// Returns a visibility boolean, not a touch mode. NIS commands bypass the frontend request byte.
inline int ReadRenderedLetterbox(uint32_t hi, uintptr_t guestBase, UiSignals* observed) {
    if (hi < kEffectsRoot + sizeof(uint32_t)
            || !Matches(kEffectsGetter, kEffectsSignature, hi, guestBase)
            || !Matches(kBarsOwner, kBarsOwnerSignature, hi, guestBase)
            || !Matches(kBarsGetter, kBarsSignature, hi, guestBase)
            || !Matches(kBarsVisibleGetter, kBarsVisibleSignature, hi, guestBase)
            || !Matches(kTweenGetter, kTweenSignature, hi, guestBase)) return kUnknown;
    const auto* slot = reinterpret_cast<const uint32_t*>(guestBase + kEffectsRoot);
    const uint32_t context = __atomic_load_n(slot, __ATOMIC_ACQUIRE);
    uint8_t parent[0x30]{}, effect[0x38]{};
    if (!IsGuestHeapRange(context, sizeof(parent))
            || !SafeCopy(parent, guestBase + context, sizeof(parent))) return kUnknown;
    const uint32_t bars = U32(parent + 0x2c);
    if (!IsGuestHeapRange(bars, sizeof(effect))
            || !SafeCopy(effect, guestBase + bars, sizeof(effect))) return kUnknown;
    uint32_t currentBars = 0;
    if (__atomic_load_n(slot, __ATOMIC_ACQUIRE) != context
            || !SafeCopy(&currentBars, guestBase + context + 0x2c, sizeof(currentBars))
            || currentBars != bars) return kUnknown;
    float opacity, size;
    std::memcpy(&opacity, effect + 0x18, sizeof(opacity));
    std::memcpy(&size, effect + 0x28, sizeof(size));
    if (effect[0x0d] != 1 || effect[0x0c] > 1 || effect[0x14] > 1 || effect[0x24] > 1 || effect[0x34] > 1
            || !std::isfinite(opacity) || !std::isfinite(size)
            || opacity < 0 || opacity > 1 || size < 0 || size > 1) return kUnknown;
    const int visible = opacity > 0 && size > 0 ? 1 : 0;
    if (observed) {
        observed->renderLetterbox = visible;
        observed->barsOpacity = opacity;
        observed->barsSize = size;
    }
    return visible;
}

inline int ReadFrontendTransition(uint32_t hi, uintptr_t guestBase, UiSignals* observed) {
    if (hi < kFrontendRoot + sizeof(uint32_t)
            || !Matches(kFrontendRootGetter, kFrontendRootSignature, hi, guestBase)
            || !Matches(kLoadingOwner, kLoadingOwnerSignature, hi, guestBase)
            || !Matches(kTransitionCtor, kTransitionCtorSignature, hi, guestBase)
            || !Matches(kTransitionActive, kTransitionActiveSignature, hi, guestBase)
            || !Matches(kTransitionDispatch, kTransitionDispatchSignature, hi, guestBase)
            || !Matches(kTransitionModes, kTransitionModesSignature, hi, guestBase)) return kUnknown;
    const auto* slot = reinterpret_cast<const uint32_t*>(guestBase + kFrontendRoot);
    const uint32_t root = __atomic_load_n(slot, __ATOMIC_ACQUIRE);
    uint8_t parent[kTransitionOffset + 0x14]{};
    if (!IsGuestHeapRange(root, sizeof(parent)) || !SafeCopy(parent, guestBase + root, sizeof(parent))
            || __atomic_load_n(slot, __ATOMIC_ACQUIRE) != root || U32(parent) != kFrontendVtable) return kUnknown;
    const uint8_t* state = parent + kTransitionOffset;
    const uint32_t phase = U32(state), screen = U32(state + 4), queued = U32(state + 0x10);
    if (phase > 2 || screen < 1 || screen > 10 || queued > 10 || state[8] > 1
            || state[0x0e] > 1 || state[0x0f] > 1) return kUnknown;
    // These fullscreen FE states overlay gameplay. HUD visibility can be restored behind a loader.
    // Modes 3..6 are ordinary scan/edge gameplay effects and must never hide action keys by themselves.
    const bool fullscreen = screen == 1 || screen == 2 || screen == 7 || screen == 8 || screen == 9 || screen == 10;
    const bool active = phase <= 1 && fullscreen;
    if (observed) {
        observed->transition = active ? 1 : 0;
        observed->transitionPhase = int(phase);
        observed->transitionScreen = int(screen);
        observed->streamWait = state[0x0f];
        observed->queuedScreen = int(queued);
    }
    return active ? kMenu : kGame;
}

inline int ReadCinematicHud(uint32_t hi, uintptr_t guestBase, UiSignals* observed) {
    if (!Matches(kHudOwner, kHudOwnerSignature, hi, guestBase)
            || !Matches(kHudGetter, kHudSignature, hi, guestBase)
            || !Matches(kHudVisibleGetter, kHudVisibleSignature, hi, guestBase)
            || !Matches(kLetterboxSetter, kLetterboxSignature, hi, guestBase)) return kUnknown;
    const auto* rootSlot = reinterpret_cast<const uint32_t*>(guestBase + kFrontendRoot);
    const uint32_t root = __atomic_load_n(rootSlot, __ATOMIC_ACQUIRE);
    constexpr size_t parentSize = 0x205;
    uint8_t parent[parentSize]{};
    if (!IsGuestHeapRange(root, parentSize) || !SafeCopy(parent, guestBase + root, sizeof(parent))
            || __atomic_load_n(rootSlot, __ATOMIC_ACQUIRE) != root || U32(parent) != kFrontendVtable
            || parent[kLoadingOffset] > 1 || parent[0x1cc] > 1 || parent[0x204] > 1) return kUnknown;
    if (observed) { observed->loading = parent[kLoadingOffset]; observed->letterbox = parent[0x204]; }
    if (parent[kLoadingOffset] == 1) return kMenu; // Loading may begin between the two frontend snapshots.

    // The tutorial prompt is not the task runner's enabled bit. FEHud's frame callback forwards
    // its current ButtonHint component from +0x194; that component uses -1 for no hint and 0..18
    // for the currently selected interaction prompt. Check this before the HUD-init early return.
    if (Matches(kButtonHintOwnerGetter, kButtonHintOwnerSignature, hi, guestBase)
            && Matches(kButtonHintSetter, kButtonHintSetterSignature, hi, guestBase)) {
        const uint32_t hintObject = U32(parent + 0x194);
        uint8_t hintState[kButtonHintObjectSize]{};
        if (IsGuestHeapRange(hintObject, sizeof(hintState))
                && SafeCopy(hintState, guestBase + hintObject, sizeof(hintState))
                && __atomic_load_n(rootSlot, __ATOMIC_ACQUIRE) == root) {
            const uint32_t hintVtable = U32(hintState);
            const int32_t hintIndex = int32_t(U32(hintState + 0x35c));
            if (hintVtable == kButtonHintVtable && (hintIndex == -1 || (hintIndex >= 0 && hintIndex <= 18))) {
                if (observed) observed->buttonHint = hintIndex;
                if (hintIndex >= 0) return kActionPrompt;
            }
        }
    }
    if (parent[0x1cc] == 0) return kGame; // HUD objects do not exist until the controller is initialized.
    const uint32_t map = U32(parent + 0x180), health = U32(parent + 0x184);
    uint8_t mapState[12]{}, healthState[8]{};
    if (!IsGuestHeapRange(map, sizeof(mapState)) || !IsGuestHeapRange(health, sizeof(healthState))
            || !SafeCopy(mapState, guestBase + map, sizeof(mapState))
            || !SafeCopy(healthState, guestBase + health, sizeof(healthState))
            || U32(mapState) != kMinimapVtable || U32(healthState) != kHealthVtable
            || mapState[8] > 1 || healthState[4] > 1) return kUnknown;
    // Check the owner and child pointers again; a scene teardown must not publish stale visibility.
    uint32_t currentChildren[2]{};
    if (__atomic_load_n(rootSlot, __ATOMIC_ACQUIRE) != root
            || !SafeCopy(currentChildren, guestBase + root + 0x180, sizeof(currentChildren))
            || currentChildren[0] != map || currentChildren[1] != health) return kUnknown;
    if (observed) { observed->minimap = mapState[8]; observed->health = healthState[4]; }

    if (mapState[8] != 0 || healthState[4] != 0) return kGame;
    if (parent[0x204] == 1) return kMenu;
    const int rendered = ReadRenderedLetterbox(hi, guestBase, observed);
    if (rendered == 1) return kMenu;

    // DisablePlayerControlAction pushes an invalid entity handle. Read player 0's control stack only
    // when both HUD elements are hidden; ordinary stuns/attacks with visible HUD must remain game mode.
    if (hi <= kPlayerControlRoot + sizeof(uint32_t) - 1
            || !Matches(kControlGetter, kControlSignature, hi, guestBase)) return kUnknown;
    const auto* countSlot = reinterpret_cast<const uint32_t*>(guestBase + kPlayerCount);
    const auto* controlSlot = reinterpret_cast<const uint32_t*>(guestBase + kPlayerControlRoot);
    const uint32_t players = __atomic_load_n(countSlot, __ATOMIC_ACQUIRE);
    const uint32_t control = __atomic_load_n(controlSlot, __ATOMIC_ACQUIRE);
    uint32_t stack[5]{}; // Four entity handles followed by stack size.
    if (players == 0 || players > 8 || !IsGuestHeapRange(control, sizeof(stack))
            || !SafeCopy(stack, guestBase + control, sizeof(stack)) || stack[4] > 4
            || __atomic_load_n(controlSlot, __ATOMIC_ACQUIRE) != control
            || __atomic_load_n(countSlot, __ATOMIC_ACQUIRE) != players) return kUnknown;
    const bool owned = stack[4] != 0 && (stack[stack[4] - 1] & 0xffffu) != 0xffffu;
    if (observed) observed->playerControl = owned ? 1 : 0;
    // A known disabled owner still selects menu if optional render-effect metadata is unavailable.
    return owned ? (rendered == kUnknown ? kUnknown : kGame) : kMenu;
}

inline int Read(const std::atomic<float>* fps, const uint32_t* imageLo, const uint32_t* imageHi,
                uintptr_t guestBase = kGuestBase, UiSignals* observed = nullptr) {
    if (observed) *observed = {};
    // main.cpp publishes FPS only after image relocation, DllMain, and EngineInitialize complete.
    // Its release/acquire ordering also publishes the bounds and the persistent image mapping.
    if (!fps || !imageLo || !imageHi || !(fps->load(std::memory_order_acquire) > 0)) return kUnknown;
    const uint32_t lo = *imageLo, hi = *imageHi;
    if (lo != kImageBase || hi <= kFrontendFlag || hi > kImageLimit) return kUnknown;
    if (std::memcmp(reinterpret_cast<const void*>(guestBase + kSetter), kSetterSignature,
                    sizeof(kSetterSignature)) != 0) return kUnknown;
    const auto* flag = reinterpret_cast<const uint8_t*>(guestBase + kFrontendFlag);
    const uint8_t value = __atomic_load_n(flag, __ATOMIC_ACQUIRE);
    // Preserve the independently verified main/pause menu path if cursor metadata is unavailable.
    if (value == 1) return kMenu;
    if (value != 0 || hi <= kCursorFlag) return kUnknown;
    if (std::memcmp(reinterpret_cast<const void*>(guestBase + kCursorGetter), kCursorSignature,
                    sizeof(kCursorSignature)) != 0) return kUnknown;
    const auto* cursor = reinterpret_cast<const uint8_t*>(guestBase + kCursorFlag);
    const uint8_t visible = __atomic_load_n(cursor, __ATOMIC_ACQUIRE);
    if (visible == 1) return kMenu;
    if (visible != 0 || hi <= kFmvHandle + sizeof(uint32_t) - 1) return kUnknown;
    if (std::memcmp(reinterpret_cast<const void*>(guestBase + kFmvGetter), kFmvSignature,
                    sizeof(kFmvSignature)) != 0) return kUnknown;
    const auto* fmvReady = reinterpret_cast<const uint8_t*>(guestBase + kFmvReadyFlag);
    const uint8_t ready = __atomic_load_n(fmvReady, __ATOMIC_ACQUIRE);
    if (ready > 1) return kUnknown;
    if (ready == 1) {
        const auto* currentMovie = reinterpret_cast<const uint32_t*>(guestBase + kFmvHandle);
        if (__atomic_load_n(currentMovie, __ATOMIC_ACQUIRE) != 0) return kMenu;
    }
    const int loadingMode = ReadLoading(hi, guestBase, observed);
    if (loadingMode != kGame) return loadingMode;
    const int transitionMode = ReadFrontendTransition(hi, guestBase, observed);
    const int cinematicMode = ReadCinematicHud(hi, guestBase, observed);
    if (cinematicMode == kActionPrompt) return kActionPrompt;
    if (transitionMode == kMenu) return kMenu;
    // Existing conclusive cinematic paths still work if optional transition metadata is unavailable.
    return cinematicMode == kGame && transitionMode == kUnknown ? kUnknown : cinematicMode;
}
} // namespace touch_mode
