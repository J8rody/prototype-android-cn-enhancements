#include <sys/mman.h>
#include <unistd.h>
#include <atomic>
#include <cstdio>
#include <cstring>
#include <limits>
#include <utility>
#include "../touch_mode_state.h"

int main() {
    unsigned checks = 0;
    auto check = [&](bool ok, const char* name) {
        ++checks;
        if (!ok) std::printf("FAIL: %s\n", name);
        return ok;
    };
    constexpr size_t size = 0x02400000, imageSize = 0x01400000;
    void* mapping = mmap(nullptr, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
    if (mapping == MAP_FAILED) return 2;
    uintptr_t base = reinterpret_cast<uintptr_t>(mapping) - touch_mode::kImageBase;
    std::atomic<float> fps{0};
    uint32_t lo = touch_mode::kImageBase, hi = lo + imageSize;
    auto* setter = reinterpret_cast<uint8_t*>(base + touch_mode::kSetter);
    auto* flag = reinterpret_cast<uint8_t*>(base + touch_mode::kFrontendFlag);
    constexpr uint32_t cursorGetter = 0x7c881290u, cursorFlag = 0x7d316c97u;
    auto* getter = reinterpret_cast<uint8_t*>(base + cursorGetter);
    auto* cursor = reinterpret_cast<uint8_t*>(base + cursorFlag);
    const uint8_t cursorSignature[] = {0xa0,0x97,0x6c,0x31,0x7d,0xc3};
    std::memcpy(getter, cursorSignature, sizeof(cursorSignature));
    constexpr uint32_t fmvGetter = 0x7c82f530u, fmvReadyFlag = 0x7d30d3e5u, fmvHandle = 0x7d30d3f8u;
    auto* fmvCode = reinterpret_cast<uint8_t*>(base + fmvGetter);
    auto* fmvReady = reinterpret_cast<uint8_t*>(base + fmvReadyFlag);
    auto* fmvCurrent = reinterpret_cast<uint32_t*>(base + fmvHandle);
    const uint8_t fmvSignature[] = {0x80,0x3d,0xe5,0xd3,0x30,0x7d,0x00,0x75,0x03,0x32,0xc0,0xc3,0x56,
        0x68,0xb0,0xd3,0x30,0x7d,0xe8,0x49,0xdd,0xe0,0xff};
    std::memcpy(fmvCode, fmvSignature, sizeof(fmvSignature));
    constexpr uint32_t rootGetter = 0x7c4b0a00u, loadingGetter = 0x7c4aa800u, loadingOwner = 0x7c4b425au;
    constexpr uint32_t rootSlot = 0x7d26caf0u, frontendObject = 0x7e100000u, loadingOffset = 0xc6u;
    const uint8_t rootSignature[] = {0xa1,0xf0,0xca,0x26,0x7d,0xc3};
    const uint8_t loadingSignature[] = {0x8a,0x41,0x0e,0xc3};
    const uint8_t ownerSignature[] = {0x8d,0x8f,0xb8,0x00,0x00,0x00,0xe8,0x76,0xcd,0xb6,0xff};
    std::memcpy(reinterpret_cast<void*>(base + rootGetter), rootSignature, sizeof(rootSignature));
    std::memcpy(reinterpret_cast<void*>(base + loadingGetter), loadingSignature, sizeof(loadingSignature));
    std::memcpy(reinterpret_cast<void*>(base + loadingOwner), ownerSignature, sizeof(ownerSignature));
    auto* root = reinterpret_cast<uint32_t*>(base + rootSlot);
    auto* object = reinterpret_cast<uint8_t*>(base + frontendObject);
    auto* loading = object + loadingOffset;
    *root = frontendObject;
    const uint32_t frontendVtable = 0x7ce0f478u;
    std::memcpy(object, &frontendVtable, sizeof(frontendVtable));
    constexpr uint32_t buttonHintObject = 0x7e160000u;
    constexpr uint32_t buttonHintOwnerGetter = 0x7c4b1170u, buttonHintSetter = 0x7c4cf240u;
    auto* buttonHint = reinterpret_cast<uint8_t*>(base + buttonHintObject);
    const uint32_t buttonHintVtable = touch_mode::kButtonHintVtable;
    std::memcpy(buttonHint, &buttonHintVtable, sizeof(buttonHintVtable));
    const int32_t noButtonHint = -1;
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    std::memcpy(object + 0x194, &buttonHintObject, sizeof(buttonHintObject));
    constexpr uint32_t hudOwner = 0x7c4b4265u, hudGetter = 0x7c4c0ab0u, hudVisibleGetter = 0x7c4c0440u;
    constexpr uint32_t letterboxSetter = 0x7c4b0d10u, controlGetter = 0x7c0b76d7u;
    constexpr uint32_t controlCountSlot = 0x7d30d318u, controlRootSlot = 0x7d30d31cu;
    constexpr uint32_t minimapObject = 0x7e110000u, healthObject = 0x7e120000u, controlObject = 0x7e130000u;
    const uint8_t hudOwnerCode[] = {0x8d,0x8f,0x80,0x01,0x00,0x00,0xe8,0x9c,0x5e,0xb8,0xff};
    const uint8_t hudGetterCode[] = {0x56,0x8b,0xf1,0x80,0x7e,0x4c,0x00,0x75,0x05,0x83,0xc8,0xff,0x5e,0xc3,
        0x8b,0x0e,0x57,0x83,0xc1,0x04,0x33,0xff,0xe8,0x32,0xba,0xb6,0xff,0x84,0xc0,0x74,0x05,
        0xbf,0x01,0x00,0x00,0x00,0x8b,0x4e,0x04,0xe8,0x21,0xba,0xb6,0xff,0x84,0xc0,0x74,0x03,0x83,0xcf,0x02};
    const uint8_t hudVisibleCode[] = {0x8a,0x41,0x04,0xc3};
    const uint8_t letterboxCode[] = {0x8a,0x44,0x24,0x04,0x84,0xc0,0x88,0x81,0x04,0x02,0x00,0x00};
    const uint8_t controlCode[] = {0x8b,0xc6,0x69,0xc0,0xe0,0x00,0x00,0x00,0x03,0x05,0x1c,0xd3,0x30,0x7d,0x5e,0xc3};
    const uint8_t buttonHintOwnerCode[] = {0x8b,0x89,0x94,0x01,0x00,0x00,0x85,0xc9,0x74,0x05,
        0xe9,0x8e,0x22,0xb6,0xff};
    const uint8_t buttonHintSetterCode[] = {0x8b,0x44,0x24,0x04,0x53,0x55,0x56,0x8b,0xf1,0x39,
        0x86,0x5c,0x03,0x00,0x00,0x57};
    std::memcpy(reinterpret_cast<void*>(base + hudOwner), hudOwnerCode, sizeof(hudOwnerCode));
    std::memcpy(reinterpret_cast<void*>(base + hudGetter), hudGetterCode, sizeof(hudGetterCode));
    std::memcpy(reinterpret_cast<void*>(base + hudVisibleGetter), hudVisibleCode, sizeof(hudVisibleCode));
    std::memcpy(reinterpret_cast<void*>(base + letterboxSetter), letterboxCode, sizeof(letterboxCode));
    std::memcpy(reinterpret_cast<void*>(base + controlGetter), controlCode, sizeof(controlCode));
    std::memcpy(reinterpret_cast<void*>(base + buttonHintOwnerGetter), buttonHintOwnerCode, sizeof(buttonHintOwnerCode));
    std::memcpy(reinterpret_cast<void*>(base + buttonHintSetter), buttonHintSetterCode, sizeof(buttonHintSetterCode));
    std::memcpy(object + 0x180, &minimapObject, sizeof(minimapObject));
    std::memcpy(object + 0x184, &healthObject, sizeof(healthObject));
    object[0x1cc] = 1;
    auto* minimap = reinterpret_cast<uint8_t*>(base + minimapObject);
    auto* health = reinterpret_cast<uint8_t*>(base + healthObject);
    auto* control = reinterpret_cast<uint32_t*>(base + controlObject);
    const uint32_t minimapVtable = 0x7ce11734u, healthVtable = 0x7ce16218u;
    std::memcpy(minimap, &minimapVtable, sizeof(minimapVtable));
    std::memcpy(health, &healthVtable, sizeof(healthVtable));
    minimap[8] = health[4] = 1;
    *reinterpret_cast<uint32_t*>(base + controlCountSlot) = 1;
    *reinterpret_cast<uint32_t*>(base + controlRootSlot) = controlObject;
    control[0] = 0x00010001u;
    control[4] = 1;
    // Independently audited PE instructions and object layout for the NIS render effect.
    constexpr uint32_t effectsSlot = 0x7d30ccd0u, effectsObject = 0x7e140000u, barsObject = 0x7e150000u;
    const uint8_t effectsGetterCode[] = {0xa1,0xd0,0xcc,0x30,0x7d,0xc3};
    const uint8_t barsOwnerCode[] = {0x8b,0xc8,0xe8,0x49,0xff,0x03,0x00,0xeb,0x02,0x33,0xc0,
        0x89,0x46,0x2c,0xc6,0x40,0x0d,0x01};
    const uint8_t barsGetterCode[] = {0x8b,0x49,0x2c,0xe9,0xd8,0x0b,0x04,0x00};
    const uint8_t barsVisibleCode[] = {0x8b,0xd1,0x8d,0x4a,0x24,0xe8,0x16,0xfa,0xff,0xff,0xd9,0xee,
        0xd9,0xc0,0xd9,0xca,0xdf,0xea,0xdd,0xd9,0x9f,0xf6,0xc4,0x44,0x7b,0x18,0x8d,0x4a,0x14,
        0xe8,0xfe,0xf9,0xff,0xff,0xdf,0xe9,0xdd,0xd8,0x9f,0xf6,0xc4,0x44,0x7b,0x08,0xb8,0x01,
        0x00,0x00,0x00,0xc3,0xdd,0xd8,0x33,0xc0,0xc3};
    const uint8_t tweenGetterCode[] = {0xd9,0x41,0x04,0xc3};
    std::memcpy(reinterpret_cast<void*>(base + 0x7c817b00u), effectsGetterCode, sizeof(effectsGetterCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c8bd200u), barsOwnerCode, sizeof(barsOwnerCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c8bcb40u), barsGetterCode, sizeof(barsGetterCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c8fd720u), barsVisibleCode, sizeof(barsVisibleCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c8fd140u), tweenGetterCode, sizeof(tweenGetterCode));
    auto* effectsRoot = reinterpret_cast<uint32_t*>(base + effectsSlot);
    auto* effects = reinterpret_cast<uint8_t*>(base + effectsObject);
    auto* bars = reinterpret_cast<uint8_t*>(base + barsObject);
    *effectsRoot = effectsObject;
    std::memcpy(effects + 0x2c, &barsObject, sizeof(barsObject));
    bars[0x0d] = 1;
    auto setFloat = [](uint8_t* p, float value) { std::memcpy(p, &value, sizeof(value)); };
    const uint8_t transitionCtorCode[] = {0xc7,0x06,0x02,0x00,0x00,0x00,0xc7,0x46,0x04,0x01,0x00,0x00,0x00};
    const uint8_t transitionActiveCode[] = {0x8b,0x01,0x85,0xc0,0x74,0x08,0x83,0xf8,0x01,0x74,0x03,0x33,0xc0,
        0xc3,0xb8,0x01,0x00,0x00,0x00,0xc3};
    const uint8_t transitionDispatchCode[] = {0x8d,0x43,0xff,0x83,0xf8,0x09,0x57,0x89,0x5e,0x04,0xbf,0x65,
        0x53,0xd9,0x7c,0x77,0x66,0xff,0x24,0x85,0xd4,0xb0,0x4a,0x7c};
    const uint8_t transitionModesCode[] = {0x1e,0xb0,0x4a,0x7c,0x37,0xb0,0x4a,0x7c,0x5c,0xb0,0x4a,0x7c,
        0x63,0xb0,0x4a,0x7c,0x6a,0xb0,0x4a,0x7c,0x71,0xb0,0x4a,0x7c,0x4e,0xb0,0x4a,0x7c,
        0x55,0xb0,0x4a,0x7c,0x78,0xb0,0x4a,0x7c,0x25,0xb0,0x4a,0x7c};
    std::memcpy(reinterpret_cast<void*>(base + 0x7c4abc9cu), transitionCtorCode, sizeof(transitionCtorCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c3e8810u), transitionActiveCode, sizeof(transitionActiveCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c4ab006u), transitionDispatchCode, sizeof(transitionDispatchCode));
    std::memcpy(reinterpret_cast<void*>(base + 0x7c4ab0d4u), transitionModesCode, sizeof(transitionModesCode));
    auto setU32 = [](uint8_t* p, uint32_t value) { std::memcpy(p, &value, sizeof(value)); };
    setU32(object + 0xb8, 2); setU32(object + 0xbc, 1); object[0xc0] = 1;
    const uint8_t audited[] = {0x8a,0x44,0x24,0x04,0x84,0xc0,0xa2,0x99,0x59,0x31,0x7d,0x0f,0x94,0xc0};
    std::memcpy(setter, audited, sizeof(audited));
    auto read = [&] { return touch_mode::Read(&fps, &lo, &hi, base); };
    bool pass = true;
    pass &= check(touch_mode::SafeSelfReadAvailable(), "kernel permits safe reads of this process");
    pass &= check(read() == -1, "startup has no game mode");
    fps.store(60);
    *flag = 1; pass &= check(read() == 0, "frontend flag selects menu");
    *flag = 0; pass &= check(read() == 1, "gameplay flag restores game");
    *flag = 1; pass &= check(read() == 0, "pause transition selects menu");
    *flag = 0; pass &= check(read() == 1, "resume transition selects game");
    *cursor = 1; pass &= check(read() == 0, "visible game cursor selects menu without frontend flag");
    *flag = 1; pass &= check(read() == 0, "frontend and cursor both select menu");
    *flag = 0; *cursor = 0; pass &= check(read() == 1, "hiding popup cursor restores gameplay");
    *loading = 1;
    pass &= check(read() == 0, "loading save without cursor or frontend flag selects menu");
    *loading = 0; *cursor = 1;
    pass &= check(read() == 0, "load complete continue prompt stays menu after loading flag clears");
    *cursor = 0;
    pass &= check(read() == 1, "continue restores gameplay only after loading and cursor both clear");
    *loading = 1;
    pass &= check(read() == 0, "in-game reload enters menu before cursor is released");
    *loading = 0;
    *loading = 2; pass &= check(read() == -1, "invalid loading boolean is not treated as gameplay");
    *loading = 255; pass &= check(read() == -1, "corrupt loading state is rejected");
    *flag = 1; pass &= check(read() == 0, "known frontend menu wins over invalid loading data");
    *flag = 0; *cursor = 1; pass &= check(read() == 0, "cursor popup wins over invalid loading data");
    *cursor = 0; *fmvReady = 1; *fmvCurrent = 0x100;
    pass &= check(read() == 0, "Bink video wins over invalid loading data");
    *fmvCurrent = 0; *loading = 0;
    for (auto region : {std::pair<uint32_t,size_t>{rootGetter,sizeof(rootSignature)},
                        {loadingGetter,sizeof(loadingSignature)}, {loadingOwner,sizeof(ownerSignature)}}) {
        auto* code = reinterpret_cast<uint8_t*>(base + region.first);
        for (size_t i = 0; i < region.second; ++i) {
            code[i] ^= 1;
            pass &= check(read() == -1, "every loading metadata signature byte is validated");
            *cursor = 1;
            pass &= check(read() == 0, "known cursor popup works with unsupported loading metadata");
            *cursor = 0;
            code[i] ^= 1;
        }
    }
    *root = 0; pass &= check(read() == -1, "missing frontend object leaves mode unknown");
    for (uint32_t invalid : {0x00001000u, 0x00fffffcu, frontendObject + 1, 0x7ffffffcu,
                             0x80000000u, 0xfffffffcu, 0x7c000000u, 0x7dfffffcu}) {
        *root = invalid;
        pass &= check(read() == -1, "invalid or image-overlapping dynamic root is rejected before copy");
    }
    *root = frontendObject;
    object[0] ^= 1; pass &= check(read() == -1, "unexpected frontend object vtable is rejected");object[0] ^= 1;
    const size_t pageSize = size_t(sysconf(_SC_PAGESIZE));
    bool protectedPage = mprotect(object, pageSize, PROT_NONE) == 0;
    pass &= check(protectedPage, "fixture can protect owned dynamic-object memory");
    if (protectedPage) {
        pass &= check(read() == -1, "unmapped or inaccessible frontend object does not crash the reader");
        pass &= check(mprotect(object, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores object page");
    }
    auto* nextPage = object + pageSize;
    const bool nextProtected = mprotect(nextPage, pageSize, PROT_NONE) == 0;
    pass &= check(nextProtected, "fixture can protect the next snapshot page");
    if (nextProtected) {
        *root = frontendObject + uint32_t(pageSize) - 16;
        pass &= check(read() == -1, "partial kernel copy across unreadable page is rejected");
        pass &= check(mprotect(nextPage, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores next page");
        *root = frontendObject;
    }
    pass &= check(read() == 1, "safe reader recovers after invalid dynamic snapshots");
    *loading = 1; pass &= check(read() == 0, "loading detection still works after recovery");*loading = 0;
    object[0x204] = 1;
    pass &= check(read() == 1, "letterbox alone with visible gameplay HUD does not hide controls");
    minimap[8] = 0;
    pass &= check(read() == 1, "hiding only minimap does not classify a cutscene");
    minimap[8] = 1; health[4] = 0;
    pass &= check(read() == 1, "hiding only health does not classify a cutscene");
    minimap[8] = 0;
    pass &= check(read() == 0, "post-load camera with black bars and both HUD elements hidden selects menu");
    touch_mode::UiSignals promptSignals;
    const int32_t grabHint = 3;
    std::memcpy(buttonHint + 0x35c, &grabHint, sizeof(grabHint));
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &promptSignals) == touch_mode::kActionPrompt
                  && promptSignals.buttonHint == grabHint && promptSignals.renderLetterbox == 1,
                  "active contextual button hint restores gameplay touch controls during letterboxed camera");
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    pass &= check(read() == 0, "clearing the contextual hint returns to cinematic menu mode");
    const int32_t invalidHint = 19;
    std::memcpy(buttonHint + 0x35c, &invalidHint, sizeof(invalidHint));
    pass &= check(read() == 0, "invalid optional button-hint state does not override cinematic detection");
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    const uint32_t savedHintVtable = touch_mode::U32(buttonHint);
    setU32(buttonHint, 0);
    std::memcpy(buttonHint + 0x35c, &grabHint, sizeof(grabHint));
    pass &= check(read() == 0, "unknown button-hint component falls back to cinematic menu mode");
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    setU32(buttonHint, savedHintVtable);
    for (auto region : {std::pair<uint32_t,size_t>{buttonHintOwnerGetter,sizeof(buttonHintOwnerCode)},
                        {buttonHintSetter,sizeof(buttonHintSetterCode)}}) {
        auto* code = reinterpret_cast<uint8_t*>(base + region.first);
        for (size_t i = 0; i < region.second; ++i) {
            code[i] ^= 1;
            std::memcpy(buttonHint + 0x35c, &grabHint, sizeof(grabHint));
            pass &= check(read() == 0, "unverified button-hint code cannot override cinematic detection");
            std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
            code[i] ^= 1;
        }
    }
    object[0x204] = 0;
    pass &= check(read() == 1, "controllable gameplay with manually hidden HUD keeps game mode");
    control[0] = 0x0000ffffu;
    pass &= check(read() == 0, "both HUD elements hidden and no controlled player selects menu without bars");
    control[4] = 0;
    pass &= check(read() == 0, "empty player-control stack and hidden HUD selects menu");
    minimap[8] = health[4] = 1;
    pass &= check(read() == 1, "normal HUD returns game mode even during brief control disable");
    control[4] = 1; control[0] = 0x00010001u;
    touch_mode::UiSignals signals;
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 1
                  && signals.loading == 0 && signals.letterbox == 0 && signals.minimap == 1 && signals.health == 1,
                  "normal gameplay diagnostics expose real sampled HUD flags");
    const uint32_t normalKey = signals.Key();
    minimap[8] = health[4] = 0; object[0x204] = 1;
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 0
                  && signals.letterbox == 1 && signals.minimap == 0 && signals.health == 0
                  && signals.Key() != normalKey, "cinematic diagnostic key changes with the verified signal combination");
    for (auto region : {std::pair<uint32_t,size_t>{hudOwner,sizeof(hudOwnerCode)},
                        {hudGetter,sizeof(hudGetterCode)}, {hudVisibleGetter,sizeof(hudVisibleCode)},
                        {letterboxSetter,sizeof(letterboxCode)}}) {
        auto* code = reinterpret_cast<uint8_t*>(base + region.first);
        for (size_t i = 0; i < region.second; ++i) {
            code[i] ^= 1;
            pass &= check(read() == -1, "every cinematic HUD signature byte is checked");
            *loading = 1;
            pass &= check(read() == 0, "accepted loading path does not depend on cinematic HUD metadata");
            *loading = 0;
            code[i] ^= 1;
        }
    }
    object[0x204] = 0; control[0] = 0xffffu;
    for (size_t i = 0; i < sizeof(controlCode); ++i) {
        auto* code = reinterpret_cast<uint8_t*>(base + controlGetter);
        code[i] ^= 1;
        pass &= check(read() == -1, "every control-stack metadata byte is checked before following its pointer");
        object[0x204] = 1;
        pass &= check(read() == 0, "letterbox cinematic does not need control-stack metadata");
        object[0x204] = 0;
        code[i] ^= 1;
    }
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 0 && signals.playerControl == 0,
                  "diagnostics distinguish an unowned player control stack");
    control[0] = 0x00010001u;
    pass &= check(read() == 1, "active player control with intentionally hidden HUD stays game mode");
    control[4] = 2; control[1] = 0xffffu;
    pass &= check(read() == 0, "nested disable uses the top of the control stack");
    control[4] = 4; control[3] = 0x00010001u;
    pass &= check(read() == 1, "maximum legal stack uses its final active entity");
    control[3] = 0xffffu;
    pass &= check(read() == 0, "maximum legal disabled stack selects menu without out-of-bounds access");
    for (uint32_t badCount : {5u, 0xffffffffu}) {
        control[4] = badCount;
        pass &= check(read() == -1, "invalid control stack depth does not index untrusted memory");
    }
    control[4] = 1;
    for (uint32_t badPlayers : {0u, 9u, 0xffffffffu}) {
        *reinterpret_cast<uint32_t*>(base + controlCountSlot) = badPlayers;
        pass &= check(read() == -1, "uninitialized or corrupt player count is not a cinematic guess");
    }
    *reinterpret_cast<uint32_t*>(base + controlCountSlot) = 1;
    *reinterpret_cast<uint32_t*>(base + controlRootSlot) = 0;
    pass &= check(read() == -1, "missing player stack is safely unknown");
    *reinterpret_cast<uint32_t*>(base + controlRootSlot) = controlObject;
    object[0x204] = 1;
    object[0x1cc] = 0;
    const uint32_t missing = 0;
    std::memcpy(object + 0x180, &missing, sizeof(missing));
    pass &= check(read() == 1, "uninitialized HUD without a prompt does not infer a cutscene");
    const int32_t tutorialHint = 7;
    std::memcpy(buttonHint + 0x35c, &tutorialHint, sizeof(tutorialHint));
    pass &= check(read() == touch_mode::kActionPrompt,
                  "tutorial hint is detected before the HUD-controller initialization early return");
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    pass &= check(read() == 1, "uninitialized HUD without an active prompt keeps its prior mode behavior");
    object[0x1cc] = 1;
    pass &= check(read() == -1, "initialized HUD with missing minimap fails safely");
    std::memcpy(object + 0x180, &minimapObject, sizeof(minimapObject));
    std::memcpy(object + 0x184, &missing, sizeof(missing));
    pass &= check(read() == -1, "initialized HUD with missing health fails safely");
    std::memcpy(object + 0x184, &healthObject, sizeof(healthObject));
    minimap[0] ^= 1; pass &= check(read() == -1, "incorrect minimap class is rejected");minimap[0] ^= 1;
    health[0] ^= 1; pass &= check(read() == -1, "incorrect health class is rejected");health[0] ^= 1;
    for (auto* boolean : {minimap + 8, health + 4, object + 0x1cc, object + 0x204}) {
        uint8_t saved = *boolean;
        *boolean = 2; pass &= check(read() == -1, "non-boolean cinematic state is rejected");
        *boolean = 255; pass &= check(read() == -1, "corrupt cinematic state is rejected");
        *boolean = saved;
    }
    for (auto* region : {minimap, health, reinterpret_cast<uint8_t*>(control)}) {
        object[0x204] = region == reinterpret_cast<uint8_t*>(control) ? 0 : 1;
        bool blocked = mprotect(region, pageSize, PROT_NONE) == 0;
        pass &= check(blocked, "fixture protects an owned cinematic component page");
        if (blocked) {
            pass &= check(read() == -1, "unreadable HUD or control object is safely rejected");
            pass &= check(mprotect(region, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores cinematic component page");
        }
    }
    // The loading-only snapshot fits this page, but the larger cinematic parent snapshot must fail safely.
    const uint32_t crossingParent = frontendObject + uint32_t(pageSize) - 0x180u;
    auto* crossing = reinterpret_cast<uint8_t*>(base + crossingParent);
    std::memcpy(crossing, &frontendVtable, sizeof(frontendVtable));crossing[loadingOffset] = 0;
    const bool cinematicNextProtected = mprotect(nextPage, pageSize, PROT_NONE) == 0;
    pass &= check(cinematicNextProtected, "fixture protects the cinematic parent snapshot tail");
    if (cinematicNextProtected) {
        *root = crossingParent;
        pass &= check(read() == -1, "partial larger parent snapshot does not publish stale cinematic state");
        pass &= check(mprotect(nextPage, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores parent snapshot tail");
        *root = frontendObject;
    }
    object[0x204] = 1;
    pass &= check(read() == 0, "cinematic detection recovers after protected-page failures");
    minimap[8] = health[4] = 1;object[0x204] = 0;control[4] = 1;control[0] = 0x00010001u;
    pass &= check(read() == 1, "ending cinematic restores gameplay with all components valid");
    // Observed Mirror mission: FE bars=0, HUD hidden, valid player owner, rendered bars visible.
    minimap[8] = health[4] = 0;
    setFloat(bars + 0x18, 1.0f); setFloat(bars + 0x28, 0.1909f);
    pass &= check(read() == 0, "Mirror mission with direct NIS bars selects menu despite FE flag zero and valid control owner");
    std::memcpy(buttonHint + 0x35c, &grabHint, sizeof(grabHint));
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == touch_mode::kActionPrompt
                  && signals.buttonHint == grabHint && signals.renderLetterbox == 1,
                  "active contextual prompt takes priority over active real-time cinematic bars");
    *flag = 1;
    pass &= check(read() == touch_mode::kMenu, "real frontend menu remains menu despite a stale button hint");
    *flag = 0;*cursor = 1;
    pass &= check(read() == touch_mode::kMenu, "cursor popup remains menu despite an actionable world hint");
    *cursor = 0;*loading = 1;
    pass &= check(read() == touch_mode::kMenu, "loading remains menu despite an actionable world hint");
    *loading = 0;
    setU32(object + 0xb8, 1);setU32(object + 0xbc, 1);
    pass &= check(read() == touch_mode::kActionPrompt,
                  "confirmed world prompt takes priority over cinematic frontend transition");
    setU32(object + 0xb8, 2);setU32(object + 0xbc, 1);
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    setFloat(bars + 0x18, 0.5f); setFloat(bars + 0x28, 0.1f);
    setFloat(bars + 0x1c, 0.0f); setFloat(bars + 0x2c, 0.0f);
    pass &= check(read() == 0, "fading out rendered bars remain menu until actual opacity or size reaches zero");
    setFloat(bars + 0x18, 0.0f); setFloat(bars + 0x28, 0.0f);
    pass &= check(read() == 1, "ended NIS with hidden HUD and active player returns gameplay");
    setFloat(bars + 0x1c, 1.0f); setFloat(bars + 0x2c, 0.1909f); bars[0x34] = 1;
    pass &= check(read() == 1, "requested targets and sticky active flag alone do not mean bars are rendered");
    setFloat(bars + 0x18, 1.0f);
    pass &= check(read() == 1, "opacity without any current bar size does not select menu");
    setFloat(bars + 0x18, 0.0f); setFloat(bars + 0x28, 0.1909f);
    pass &= check(read() == 1, "nonzero size with transparent bars does not select menu");
    setFloat(bars + 0x18, 1.0f);
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 0
                  && signals.renderLetterbox == 1 && signals.letterbox == 0
                  && signals.barsOpacity == 1.0f && signals.barsSize > 0.19f,
                  "diagnostics distinguish NIS rendered bars from frontend requested bars");
    minimap[8] = 1;
    pass &= check(read() == 1, "visible minimap keeps gameplay even when rendered bars are present");
    minimap[8] = 0; health[4] = 1;
    pass &= check(read() == 1, "visible health keeps gameplay even when rendered bars are present");
    health[4] = 0;
    for (auto region : {std::pair<uint32_t,size_t>{0x7c817b00u,sizeof(effectsGetterCode)},
                       {0x7c8bd200u,sizeof(barsOwnerCode)}, {0x7c8bcb40u,sizeof(barsGetterCode)},
                       {0x7c8fd720u,sizeof(barsVisibleCode)}, {0x7c8fd140u,sizeof(tweenGetterCode)}}) {
        auto* code = reinterpret_cast<uint8_t*>(base + region.first);
        for (size_t i = 0; i < region.second; ++i) {
            code[i] ^= 1;
            pass &= check(read() == -1, "every render effect signature byte is checked before following dynamic pointers");
            object[0x204] = 1;
            pass &= check(read() == 0, "accepted frontend letterbox path does not require optional NIS metadata");
            object[0x204] = 0;
            control[0] = 0xffffu;
            pass &= check(read() == 0, "known disabled player remains menu despite missing NIS metadata");
            control[0] = 0x00010001u;
            code[i] ^= 1;
        }
    }
    for (auto* p : {bars + 0x18, bars + 0x28}) {
        const float saved = p == bars + 0x18 ? 1.0f : 0.1909f;
        for (float invalid : {-0.01f, 1.01f, std::numeric_limits<float>::quiet_NaN(),
                              std::numeric_limits<float>::infinity(), -std::numeric_limits<float>::infinity()}) {
            setFloat(p, invalid);
            pass &= check(read() == -1, "corrupt or non-finite render tween is unknown rather than a cinematic guess");
        }
        setFloat(p, saved);
    }
    for (auto* p : {bars + 0x0c, bars + 0x0d, bars + 0x14, bars + 0x24, bars + 0x34}) {
        uint8_t saved = *p;
        *p = 2; pass &= check(read() == -1, "invalid render effect boolean is safely rejected");
        *p = saved;
    }
    bars[0x0d] = 0;
    pass &= check(read() == -1, "generic full-screen fade cannot masquerade as a letterbox effect");
    bars[0x0d] = 1;
    for (uint32_t invalid : {0u, 0x1000u, effectsObject + 1, 0x7ffffffcu, 0x80000000u, 0x7c000000u}) {
        *effectsRoot = invalid;
        pass &= check(read() == -1, "invalid render context pointer never gets dereferenced");
        *effectsRoot = effectsObject;
        std::memcpy(effects + 0x2c, &invalid, sizeof(invalid));
        pass &= check(read() == -1, "invalid letterbox object pointer never gets dereferenced");
        std::memcpy(effects + 0x2c, &barsObject, sizeof(barsObject));
    }
    for (auto* p : {effects, bars}) {
        const bool blocked = mprotect(p, pageSize, PROT_NONE) == 0;
        pass &= check(blocked, "fixture protects its own render-effect page");
        if (blocked) {
            pass &= check(read() == -1, "protected render effect page fails without a crash");
            object[0x204] = 1;
            pass &= check(read() == 0, "post-load frontend letterbox still works with inaccessible render effect");
            object[0x204] = 0;
            pass &= check(mprotect(p, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores render-effect page");
        }
    }
    for (bool partialEffect : {false, true}) {
        auto* p = partialEffect ? bars : effects;
        const uint32_t crossingAddress = (partialEffect ? barsObject : effectsObject) + uint32_t(pageSize) - 0x20u;
        std::memcpy(p + pageSize - 0x20u, p, partialEffect ? 0x38 : 0x30);
        const bool blocked = mprotect(p + pageSize, pageSize, PROT_NONE) == 0;
        pass &= check(blocked, "fixture protects render snapshot tail");
        if (blocked) {
            if (partialEffect) std::memcpy(effects + 0x2c, &crossingAddress, sizeof(crossingAddress));
            else *effectsRoot = crossingAddress;
            pass &= check(read() == -1, "partial render snapshot cannot publish a false cinematic state");
            pass &= check(mprotect(p + pageSize, pageSize, PROT_READ | PROT_WRITE) == 0, "fixture restores render snapshot tail");
            *effectsRoot = effectsObject;
            std::memcpy(effects + 0x2c, &barsObject, sizeof(barsObject));
        }
    }
    pass &= check(touch_mode::ReadRenderedLetterbox(effectsSlot, 0, nullptr) == -1,
                  "render root outside image bounds fails before accessing memory");
    setFloat(bars + 0x18, 0.01f); setFloat(bars + 0x28, 0.001f);
    pass &= check(read() == 0, "early valid bar fade-in is detected without an arbitrary visibility threshold");
    setFloat(bars + 0x18, 0.0f); setFloat(bars + 0x28, 0.0f);
    pass &= check(read() == 1, "game mode recovers after invalid render snapshots and a finished cinematic");
    minimap[8] = health[4] = 1;
    setU32(object + 0xb8, 0); setU32(object + 0xbc, 2);
    pass &= check(read() == 0, "between cinematics loading fade hides actions even with loading flag zero and gameplay HUD restored");
    setU32(object + 0xb8, 1); setU32(object + 0xbc, 9);
    pass &= check(read() == 0, "after second cinematic loading cycle remains menu independently of gameplay HUD");
    setU32(object + 0xb8, 2); setU32(object + 0xbc, 1);
    pass &= check(read() == 1, "finished frontend loading releases gameplay without a fixed timer");
    for (uint32_t screen = 1; screen <= 10; ++screen) {
        setU32(object + 0xbc, screen);
        const bool blocking = screen == 1 || screen == 2 || screen == 7 || screen == 8 || screen == 9 || screen == 10;
        for (uint32_t phase = 0; phase <= 2; ++phase) {
            setU32(object + 0xb8, phase);
            pass &= check(read() == (blocking && phase < 2 ? 0 : 1),
                          "all frontend modes and phases distinguish fullscreen loaders from gameplay scan effects");
        }
    }
    setU32(object + 0xb8, 1); setU32(object + 0xbc, 9);
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 0
                  && signals.loading == 0 && signals.transition == 1 && signals.transitionPhase == 1
                  && signals.transitionScreen == 9 && signals.streamWait == 0 && signals.queuedScreen == 0,
                  "real frontend loading phase and screen mode appear in state diagnostics");
    setU32(object + 0xb8, 2); setU32(object + 0xbc, 1);
    for (auto region : {std::pair<uint32_t,size_t>{0x7c4abc9cu,sizeof(transitionCtorCode)},
                       {0x7c3e8810u,sizeof(transitionActiveCode)}, {0x7c4ab006u,sizeof(transitionDispatchCode)},
                       {0x7c4ab0d4u,sizeof(transitionModesCode)}}) {
        auto* code = reinterpret_cast<uint8_t*>(base + region.first);
        for (size_t i = 0; i < region.second; ++i) {
            code[i] ^= 1;
            pass &= check(read() == -1, "every transition signature and mode-table byte is validated");
            *loading = 1;
            pass &= check(read() == 0, "accepted independent loading flag works with unavailable transition metadata");
            *loading = 0;
            minimap[8] = health[4] = 0;
            setFloat(bars + 0x18, 1.0f); setFloat(bars + 0x28, 0.2727f);
            pass &= check(read() == 0, "accepted rendered NIS black bars work with unavailable transition metadata");
            minimap[8] = health[4] = 1;
            setFloat(bars + 0x18, 0.0f); setFloat(bars + 0x28, 0.0f);
            code[i] ^= 1;
        }
    }
    for (auto field : {std::pair<unsigned,uint32_t>{0xb8,3u}, {0xb8,0xffffffffu},
                      {0xbc,0u}, {0xbc,11u}, {0xbc,0xffffffffu}, {0xc8,11u}, {0xc8,0xffffffffu}}) {
        const uint32_t saved = touch_mode::U32(object + field.first);
        setU32(object + field.first, field.second);
        pass &= check(read() == -1, "out-of-range transition phase screen or queued request is safely unknown");
        *cursor = 1; pass &= check(read() == 0, "cursor popup takes priority over corrupt transition state"); *cursor = 0;
        setU32(object + field.first, saved);
    }
    for (auto* p : {object + 0xc0, object + 0xc7}) {
        uint8_t saved = *p;
        *p = 2; pass &= check(read() == -1, "corrupt frontend completion or stream boolean is rejected");
        *p = saved;
    }
    object[0xc7] = 1; setU32(object + 0xc8, 9);
    pass &= check(touch_mode::Read(&fps, &lo, &hi, base, &signals) == 1
                  && signals.streamWait == 1 && signals.queuedScreen == 9,
                  "queued streaming request alone does not falsely claim a loading screen is already visible");
    object[0xc7] = 0; setU32(object + 0xc8, 0);
    // Complete mission sequence: NIS -> independent loader -> NIS -> independent loader -> gameplay.
    minimap[8] = health[4] = 0;setFloat(bars + 0x18, 1.0f);setFloat(bars + 0x28, 0.2727f);
    pass &= check(read() == 0, "first real-time cinematic remains menu");
    minimap[8] = health[4] = 1;setFloat(bars + 0x18, 0.0f);setU32(object + 0xb8, 0);setU32(object + 0xbc, 2);
    pass &= check(read() == 0, "first cinematic hands off to loading without action keys appearing");
    setU32(object + 0xb8, 2);setU32(object + 0xbc, 1);minimap[8] = health[4] = 0;setFloat(bars + 0x18, 1.0f);
    pass &= check(read() == 0, "loading hands off to second cinematic without action keys appearing");
    minimap[8] = health[4] = 1;setFloat(bars + 0x18, 0.0f);setU32(object + 0xb8, 1);setU32(object + 0xbc, 9);
    pass &= check(read() == 0, "second cinematic hands off to its separate loading screen");
    setU32(object + 0xb8, 2);setU32(object + 0xbc, 1);
    pass &= check(read() == 1, "gameplay returns after independent loading ends");
    pass &= check(touch_mode::ReadFrontendTransition(rootSlot, 0, nullptr) == -1,
                  "unmapped frontend root slot fails before any pointer read");
    bool seen[65536]{}, distinct = true;
    for (unsigned encoded = 0; encoded < 2187; ++encoded) {
        touch_mode::UiSignals keyed;
        unsigned n = encoded;
        for (auto* field : {&keyed.loading, &keyed.letterbox, &keyed.minimap, &keyed.health,
                            &keyed.playerControl, &keyed.renderLetterbox, &keyed.transition}) {
            *field = int(n % 3) - 1; n /= 3;
        }
        for (unsigned mode = 0; mode < 3; ++mode) {
            const uint32_t key = keyed.Key() | mode << 14;
            distinct &= key < 65536 && !seen[key];
            if (key < 65536) seen[key] = true;
        }
    }
    pass &= check(distinct, "all diagnostic signal combinations and touch modes have distinct packed keys");
    bool detailsDistinct = true;
    for (int phase = -1; phase <= 2; ++phase) for (int screen = -1; screen <= 10; ++screen)
        for (int wait = -1; wait <= 1; ++wait) for (int queued = -1; queued <= 10; ++queued) {
            touch_mode::UiSignals keyed;
            keyed.transitionPhase=phase;keyed.transitionScreen=screen;keyed.streamWait=wait;keyed.queuedScreen=queued;
            const uint32_t key = keyed.Key();
            detailsDistinct &= (key & 0xffffu) == 0 && ((key >> 16) & 3u) == uint32_t(phase+1)
                && ((key >> 18) & 15u) == uint32_t(screen+1) && ((key >> 22) & 3u) == uint32_t(wait+1)
                && ((key >> 24) & 15u) == uint32_t(queued+1);
        }
    pass &= check(detailsDistinct, "transition diagnostics do not overlap each other or the lower signal and mode bits");
    bool hintKeysDistinct = true;
    for (int hint = -1; hint <= 18; ++hint) {
        touch_mode::UiSignals keyed;
        keyed.buttonHint = hint;
        hintKeysDistinct &= ((keyed.Key() >> 28) & 1u) == uint32_t(hint >= 0);
    }
    pass &= check(hintKeysDistinct, "button-hint diagnostics use independent state-key bits");
    minimap[8] = health[4] = 1;
    *fmvReady = 1; *fmvCurrent = 0;
    pass &= check(read() == 1, "initialized Bink subsystem without movie remains gameplay");
    *fmvCurrent = 0x12345678;
    std::memcpy(buttonHint + 0x35c, &grabHint, sizeof(grabHint));
    pass &= check(read() == touch_mode::kMenu, "active Bink playback stays menu even when a hint is pending");
    std::memcpy(buttonHint + 0x35c, &noButtonHint, sizeof(noButtonHint));
    pass &= check(read() == 0, "active Bink playback selects menu during logo or cinematic video");
    *fmvReady = 2; pass &= check(read() == -1, "invalid Bink readiness refuses mode");
    *fmvReady = 1; *fmvCurrent = 0;
    for (unsigned i = 0; i < sizeof(fmvSignature); ++i) {
        fmvCode[i] ^= 1;
        pass &= check(read() == -1, "every Bink playback getter byte is validated");
        *flag = 1;
        pass &= check(read() == 0, "frontend menu does not require Bink metadata");
        *flag = 0;
        fmvCode[i] ^= 1;
    }
    *fmvReady = 1; *fmvCurrent = 0; *cursor = 1;
    pass &= check(read() == 0, "cursor popup remains recognized when Bink is inactive");
    *cursor = 0;
    *cursor = 2; pass &= check(read() == -1, "invalid cursor boolean refuses mode");
    *cursor = 255; pass &= check(read() == -1, "corrupt cursor boolean refuses mode");
    *flag = 1; pass &= check(read() == 0, "valid frontend keeps working with invalid cursor state");
    *flag = 0; *cursor = 0;
    for (unsigned i = 0; i < sizeof(cursorSignature); ++i) {
        getter[i] ^= 1;
        pass &= check(read() == -1, "every cursor getter byte is validated");
        *flag = 1;
        pass &= check(read() == 0, "frontend does not require cursor metadata");
        *flag = 0;
        getter[i] ^= 1;
    }
    hi = cursorFlag; pass &= check(read() == -1, "cursor flag must be inside mapped image");
    hi = cursorFlag + 1; pass &= check(read() == 1, "last mapped cursor byte is accepted with FMV state inside bounds");
    *flag = 1; hi = touch_mode::kFrontendFlag + 1;
    pass &= check(read() == 0, "frontend menu still works without cursor mapping");
    *flag = 0; hi = lo + imageSize;
    *flag = 2; pass &= check(read() == -1, "invalid boolean refuses mode");
    *flag = 255; pass &= check(read() == -1, "corrupt flag refuses mode");
    *flag = 0;
    for (unsigned i = 0; i < sizeof(audited); ++i) {
        setter[i] ^= 1;
        pass &= check(read() == -1, "every signature byte is validated");
        setter[i] ^= 1;
    }
    lo = 0; pass &= check(read() == -1, "missing engine bounds");lo = touch_mode::kImageBase;
    hi = touch_mode::kFrontendFlag;pass &= check(read() == -1, "flag must be inside image");
    hi = touch_mode::kImageLimit + 1;pass &= check(read() == -1, "unsupported image range rejected");
    hi = lo + imageSize;
    fps.store(-1);pass &= check(read() == -1, "negative readiness rejected");
    fps.store(std::numeric_limits<float>::quiet_NaN());pass &= check(read() == -1, "NaN readiness rejected");
    fps.store(60);
    pass &= check(touch_mode::Read(nullptr, &lo, &hi, 0) == -1, "unbound main safe without image reads");
    pass &= check(touch_mode::Read(&fps, nullptr, &hi, 0) == -1, "unbound lower bound safe");
    pass &= check(touch_mode::Read(&fps, &lo, nullptr, 0) == -1, "unbound upper bound safe");
    munmap(mapping, size);
    if (pass) std::printf("PASS: %u native touch-mode assertions\n", checks);
    return pass ? 0 : 1;
}
