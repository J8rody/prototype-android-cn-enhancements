// The policy below is independent of game/menu classification. Static layout evidence and limitations:
// analysis/grab_prompt_v052/EVIDENCE.md and analysis/action_prompt_v053/PLAN.md.
// Grab was accepted on device; the consume/special extension still needs mission acceptance.
#pragma once
#include <cstddef>
#include <cstdint>
#include <cstring>

namespace grab_prompt {
constexpr int kUnknown = -1, kHidden = 0, kGrab = 1, kSpecial = 2;
constexpr uint32_t kImageBase = 0x7c000000, kImageLimit = 0x7e000000;
constexpr uint32_t kRootSlot = 0x7d26caf0, kRootVtable = 0x7ce0f478, kHintVtable = 0x7ce14e48;
constexpr uint32_t kFrontendFlag = 0x7d315999, kFmvReady = 0x7d30d3e5, kFmvHandle = 0x7d30d3f8;
constexpr size_t kHintBytes = 0x368, kParentBytes = 0x198;
enum Reason { WAITING, BAD_IMAGE, BAD_OWNER, NO_HINT, BAD_HINT, CHANGING, PENDING_FLUSH, NOT_ACTION_PROMPT, VISIBLE_GRAB, FRONTEND, LOADING, MOVIE, VISIBLE_SPECIAL };
inline const char* ReasonName(int reason) {
    static const char* names[] = {"waiting","image-mismatch","owner-unavailable","no-hint","hint-layout-mismatch",
        "changing","pending-flush","not-action-prompt","visible-grab","frontend","loading","movie","visible-special"};
    return reason >= WAITING && reason <= VISIBLE_SPECIAL ? names[reason] : "invalid";
}
struct Observation {
    int reason = WAITING, action = -1, visible = -1, requested = -1, hide = -1, dirty = -1;
    int frontend = -1, loading = -1;
    uint32_t root = 0, hint = 0;
    char text[128]{}, key[128]{};
};
inline uint32_t U32(const uint8_t* at) { uint32_t value; std::memcpy(&value, at, 4); return value; }
inline bool Heap(uint32_t at, size_t size) {
    return at >= 0x01000000 && (at & 3) == 0 && uint64_t(at) + size <= 0x80000000ull
            && !(at < kImageLimit && uint64_t(at) + size > kImageBase);
}
inline bool GrabText(const char* text) {
    // Exact tokens only; a general tutorial paragraph mentioning E must not reveal this control.
    return !std::strcmp(text, "$M_GRAB") || !std::strcmp(text, "M_GRAB")
            || !std::strcmp(text, "GRAB") || !std::strcmp(text, "Grab")
            || !std::strcmp(text, "\xe6\x8a\x93\xe5\x8f\x96")
            || !std::strcmp(text, "\xd7\xa5\xc8\xa1");
}
inline bool KeyE(const char* text) { return !std::strcmp(text, "E") || !std::strcmp(text, "e"); }
inline bool ConsumeText(const char* text) {
    return !std::strcmp(text, "$CONSUME") || !std::strcmp(text, "CONSUME")
            || !std::strcmp(text, "Consume") || !std::strcmp(text, u8"同化") || !std::strcmp(text, u8"吞噬");
}
inline bool RightMouseKey(const char* text) {
    // 104cee4b..104ceeed selects the WRMSE graphic and leaves the keyboard text fields empty.
    return !text[0] || !std::strcmp(text, "WRMSE") || !std::strcmp(text, "RMB");
}
inline int Classify(Observation& out, const char* back, const char* down) {
    if (out.visible != 1 || out.requested != 1 || out.hide == 1) { out.reason = NO_HINT; return kHidden; }
    if (out.dirty) { out.reason = PENDING_FLUSH; return kHidden; }
    const bool consistent = !std::strcmp(out.text, back) && !std::strcmp(out.key, down);
    if (consistent && out.action == 2 && GrabText(out.text) && KeyE(out.key)) {
        out.reason = VISIBLE_GRAB; return kGrab;
    }
    if (consistent && out.action == 1 && ConsumeText(out.text) && RightMouseKey(out.key)) {
        out.reason = VISIBLE_SPECIAL; return kSpecial;
    }
    out.reason = NOT_ACTION_PROMPT; return kHidden;
}

// Read returns false instead of dereferencing invalid guest pointers. No engine calls or guest writes.
template<class Reader> int Read(Reader read, uint32_t lo, uint32_t hi, Observation& out) {
    out = {};
    if (lo != kImageBase || hi <= kFrontendFlag || hi > kImageLimit) { out.reason = BAD_IMAGE; return kUnknown; }
    uint8_t signature[6]{};
    const uint8_t expected[] = {0xa1,0xf0,0xca,0x26,0x7d,0xc3};
    if (!read(0x7c4b0a00, signature, sizeof(signature)) || std::memcmp(signature, expected, sizeof(signature))) {
        out.reason = BAD_IMAGE; return kUnknown;
    }
    uint8_t parent[kParentBytes]{}, hint[kHintBytes]{};
    if (!read(kRootSlot, &out.root, 4) || !Heap(out.root, sizeof(parent))
            || !read(out.root, parent, sizeof(parent)) || U32(parent) != kRootVtable) { out.reason = BAD_OWNER; return kUnknown; }
    out.loading = parent[0xc6];
    uint8_t frontend = 0, ready = 0; uint32_t movie = 0;
    if (!read(kFrontendFlag, &frontend, 1) || frontend > 1 || out.loading > 1
            || !read(kFmvReady, &ready, 1) || ready > 1 || !read(kFmvHandle, &movie, 4)) { out.reason = BAD_OWNER; return kUnknown; }
    out.frontend = frontend;
    // Genuine fullscreen UI must suppress stale hints. Cursor and cinematic/HUD flags are intentionally not gates.
    if (frontend) { out.reason = FRONTEND; return kHidden; }
    const uint32_t phase = U32(parent + 0xb8), screen = U32(parent + 0xbc);
    const bool fullscreen = screen == 1 || screen == 2 || screen == 7 || screen == 8 || screen == 9 || screen == 10;
    if (out.loading || (phase <= 1 && fullscreen)) { out.reason = LOADING; return kHidden; }
    if (ready && movie) { out.reason = MOVIE; return kHidden; }
    out.hint = U32(parent + 0x194);
    if (!out.hint) { out.reason = NO_HINT; return kHidden; }
    if (!Heap(out.hint, sizeof(hint)) || !read(out.hint, hint, sizeof(hint)) || U32(hint) != kHintVtable) {
        out.reason = BAD_HINT; return kUnknown;
    }
    const uint32_t offsets[] = {0x10,0xb8,0x160,0x208,0x2b0};
    const uint32_t paths[] = {0x7ce14f98,0x7ce14f40,0x7ce14ef0,0x7ce14ea4,0x7ce14e74};
    out.dirty = 0;
    for (unsigned i = 0; i < 5; ++i) {
        const auto* variable = hint + offsets[i];
        if (U32(variable + 0xa4) != paths[i] || U32(variable + 8) != (i == 4 ? 2u : 4u) || variable[0x98] > 1) {
            out.reason = BAD_HINT; return kUnknown;
        }
        out.dirty |= variable[0x98];
    }
    out.action = int32_t(U32(hint + 0x35c));
    out.visible = hint[0x2c0]; out.requested = hint[0x358]; out.hide = hint[0x365];
    if (out.visible > 1 || out.requested > 1 || out.hide > 1 || out.action < -1 || out.action > 30) {
        out.reason = BAD_HINT; return kUnknown;
    }
    char back[128]{}, down[128]{};
    char* strings[] = {out.text,back,out.key,down};
    for (unsigned i = 0; i < 4; ++i) {
        const uint32_t pointer = U32(hint + offsets[i] + 0x10);
        if (pointer == out.hint + offsets[i] + 0x18) std::memcpy(strings[i], hint + offsets[i] + 0x18, 128);
        else if (!pointer || !read(pointer, strings[i], 128)) { out.reason = BAD_HINT; return kUnknown; }
        if (!std::memchr(strings[i], 0, 128)) { strings[i][127] = 0; out.reason = BAD_HINT; return kUnknown; }
    }
    // Reject a teardown or a concurrent hint change; never expose an earlier object's control.
    uint32_t currentRoot = 0, currentHint = 0;
    uint8_t second[kHintBytes]{}, currentFrontend = 0, currentLoading = 0;
    if (!read(kRootSlot, &currentRoot, 4) || currentRoot != out.root
            || !read(out.root + 0x194, &currentHint, 4) || currentHint != out.hint
            || !read(out.hint, second, sizeof(second)) || std::memcmp(hint, second, sizeof(hint))
            || !read(kFrontendFlag, &currentFrontend, 1) || currentFrontend != frontend
            || !read(out.root + 0xc6, &currentLoading, 1) || currentLoading != out.loading) {
        out.reason = CHANGING; return kUnknown;
    }
    return Classify(out, back, down);
}
} // namespace grab_prompt
