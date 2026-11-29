#include <sys/mman.h>
#include <unistd.h>

#include <algorithm>
#include <chrono>
#include <cstdarg>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <initializer_list>
#include <map>
#include <string>
#include <thread>
#include <vector>

#include "../guest.h"

namespace {

struct TestPlane {
    int32_t allocate;
    uint32_t buffer;
    uint32_t pitch;
};

struct TestFramePlaneSet {
    TestPlane y, cr, cb, alpha;
};

struct TestFrameBuffers {
    int32_t totalFrames;
    uint32_t yWidth, yHeight, cWidth, cHeight, frameNum;
    TestFramePlaneSet frames[2];
};

constexpr uint32_t kArenaSize = 128 * 1024 * 1024;
constexpr uint32_t kGuestStack = 0x1000;
constexpr uint32_t kIoOpen = 0xf0000001;
constexpr uint32_t kIoRead = 0xf0000002;
constexpr uint32_t kIoClose = 0xf0000003;
constexpr uint32_t kSoundSystemOpen = 0xf0000010;
constexpr uint32_t kSoundOpen = 0xf0000011;
constexpr uint32_t kSoundReady = 0xf0000012;
constexpr uint32_t kSoundLock = 0xf0000013;
constexpr uint32_t kSoundUnlock = 0xf0000014;
constexpr uint32_t kSoundVolume = 0xf0000015;
constexpr uint32_t kSoundPause = 0xf0000016;
constexpr uint32_t kSoundOnOff = 0xf0000017;
constexpr uint32_t kSoundClose = 0xf0000018;
constexpr uint32_t kSoundMixBins = 0xf0000019;
constexpr uint32_t kSoundBufferSize = 64 * 1024;
uint32_t g_next = 0x10000;
std::vector<uint8_t> g_movie;
struct AudioCapture {
    uint32_t buffer = 0;
    uint32_t sampleRate = 0;
    uint32_t channels = 0;
    uint32_t bits = 0;
    uint32_t volume = 0;
    uint32_t paused = 0;
    uint32_t on = 0;
    uint64_t bytes = 0;
    uint32_t lockCalls = 0;
    bool closed = false;
};
std::map<uint32_t, AudioCapture> g_audio;
uint32_t g_audioOpens = 0;
uint32_t g_audioCloses = 0;
uint32_t g_lastSound = 0;
uint64_t g_audioBytes = 0;
bool g_audioNonzero = false;
std::map<std::string, native::ImportFn>& Imports() {
    static std::map<std::string, native::ImportFn> handlers;
    return handlers;
}
int g_closed = 0;

void Fail(const char* message) {
    std::fprintf(stderr, "FAIL: %s\n", message);
    std::exit(1);
}

uint32_t Allocate(uint32_t size) {
    uint32_t address = (g_next + 15u) & ~15u;
    if (size > kArenaSize - address) Fail("test guest arena exhausted");
    g_next = address + size;
    std::memset(native::Ptr<void>(address), 0, size);
    return address;
}

uint32_t Call(const char* name, std::initializer_list<uint32_t> args) {
    auto it = Imports().find(std::string("binkw32.dll!") + name);
    if (it == Imports().end()) Fail(name);
    Ctx ctx{};
    ctx.esp = kGuestStack;
    StackW32(ctx.esp, 0xfeedface);
    uint32_t offset = 4;
    for (uint32_t value : args) {
        StackW32(ctx.esp + offset, value);
        offset += 4;
    }
    it->second(&ctx);
    if (ctx.ret_target != 0xfeedface) Fail("Bink import did not return through the guest stack");
    return ctx.eax;
}

uint32_t ReadU32(uint32_t address) { return R32(address); }

}  // namespace

namespace native {

int SettingInt(const char* key, int fallback) {
    if (std::strcmp(key, "skip_intro_logos") != 0) return fallback;
    const char* value = std::getenv("PROTORE_SKIP_INTRO_LOGOS");
    return value ? std::atoi(value) : fallback;
}

void RegisterImports(const ImportDef* defs, size_t count) {
    for (size_t i = 0; i < count; ++i)
        Imports()[std::string(defs[i].dll) + "!" + defs[i].name] = defs[i].fn;
}

uint32_t HeapAlloc(uint32_t size) { return Allocate(size); }
void HeapFree(uint32_t) {}

uint32_t GuestCall(uint32_t target, std::initializer_list<uint32_t> args, uint32_t, uint32_t*) {
    auto it = args.begin();
    if (target == kIoOpen) {
        const uint32_t io = it[0];
        W32(io + 0x00, kIoRead);
        W32(io + 0x14, kIoClose);
        W32(io + 0x1c, 0x1234);
        return 1;
    }
    if (target == kIoRead) {
        const int64_t offset = int32_t(it[1]);
        const uint32_t output = it[2];
        const uint32_t request = it[3];
        if (offset < 0 || size_t(offset) >= g_movie.size()) return 0;
        uint32_t size = uint32_t(std::min<size_t>(request, g_movie.size() - size_t(offset)));
        std::memcpy(Ptr<void>(output), g_movie.data() + offset, size);
        return size;
    }
    if (target == kIoClose) {
        ++g_closed;
        return 0;
    }
    if (target == kSoundSystemOpen) return kSoundOpen;
    if (target == kSoundOpen) {
        const uint32_t sound = it[0];
        const uint32_t sampleRate = it[1];
        const uint32_t bits = it[2];
        const uint32_t channels = it[3];
        const uint32_t handle = it[5];
        if (sampleRate < 8000 || (channels != 1 && channels != 2) || bits != 16 || !handle)
            Fail("BINKSND open received invalid output parameters");
        AudioCapture capture{};
        capture.buffer = Allocate(kSoundBufferSize);
        capture.sampleRate = sampleRate;
        capture.channels = channels;
        capture.bits = bits;
        g_audio[sound] = capture;
        g_lastSound = sound;
        ++g_audioOpens;
        W32(sound + 0x158, kSoundReady);
        W32(sound + 0x15c, kSoundLock);
        W32(sound + 0x160, kSoundUnlock);
        W32(sound + 0x164, kSoundVolume);
        W32(sound + 0x16c, kSoundPause);
        W32(sound + 0x170, kSoundOnOff);
        W32(sound + 0x174, kSoundClose);
        W32(sound + 0x178, kSoundMixBins);
        return 1;
    }
    if (target == kSoundReady) return 1;
    if (target == kSoundLock) {
        auto found = g_audio.find(it[0]);
        if (found == g_audio.end()) Fail("audio lock referenced an unknown BINKSND block");
        W32(it[1], found->second.buffer);
        W32(it[2], kSoundBufferSize);
        ++found->second.lockCalls;
        return 1;
    }
    if (target == kSoundUnlock) {
        auto found = g_audio.find(it[0]);
        if (found == g_audio.end()) Fail("audio unlock referenced an unknown BINKSND block");
        const uint32_t bytes = it[1];
        if (bytes > kSoundBufferSize || bytes % (found->second.channels * sizeof(int16_t)))
            Fail("audio unlock returned an invalid PCM byte count");
        const int16_t* samples = native::Ptr<const int16_t>(found->second.buffer);
        for (size_t i = 0; i < bytes / sizeof(int16_t); ++i) {
            if (samples[i] != 0) {
                g_audioNonzero = true;
                break;
            }
        }
        found->second.bytes += bytes;
        g_audioBytes += bytes;
        return 0;
    }
    if (target == kSoundVolume) {
        g_audio.at(it[0]).volume = it[1];
        return 0;
    }
    if (target == kSoundPause) {
        g_audio.at(it[0]).paused = it[1];
        return 0;
    }
    if (target == kSoundOnOff) {
        g_audio.at(it[0]).on = it[1];
        return 0;
    }
    if (target == kSoundClose) {
        auto found = g_audio.find(it[0]);
        if (found == g_audio.end()) Fail("audio close referenced an unknown BINKSND block");
        found->second.closed = true;
        ++g_audioCloses;
        return 0;
    }
    if (target == kSoundMixBins) return 0;
    Fail("unexpected guest callback");
    return 0;
}

void Log(const char* format, ...) {
    va_list args;
    va_start(args, format);
    std::vfprintf(stderr, format, args);
    std::fputc('\n', stderr);
    va_end(args);
}

}  // namespace native

int main(int argc, char** argv) {
    if (argc != 2) Fail("usage: bink_test <movie.bik>");
    void* arena = mmap(reinterpret_cast<void*>(uintptr_t(native::kGuestBase)), kArenaSize,
        PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
    if (arena == MAP_FAILED || uintptr_t(arena) != native::kGuestBase) Fail("could not map the guest test arena");

    constexpr char kLogo[] = "movies/activisionRadicalLogos.bik";
    const uint32_t logo = Allocate(sizeof(kLogo));
    std::memcpy(native::Ptr<void>(logo), kLogo, sizeof(kLogo));
    setenv("PROTORE_SKIP_INTRO_LOGOS", "1", 1);
    const uint32_t heapBeforeSkip = g_next;
    if (Call("_BinkOpen@8", {logo, 0}) != 0) Fail("startup logo was not skipped");
    if (g_next != heapBeforeSkip || g_audioOpens != 0 || g_closed != 0)
        Fail("skipped startup logo allocated video/audio resources");
    unsetenv("PROTORE_SKIP_INTRO_LOGOS");

    std::ifstream input(argv[1], std::ios::binary);
    if (!input) Fail("could not open the Bink test movie");
    g_movie.assign(std::istreambuf_iterator<char>(input), std::istreambuf_iterator<char>());
    if (g_movie.size() < 12 || std::memcmp(g_movie.data(), "BIKi", 4) != 0) Fail("test file is not a Bink 1 movie");

    if (Call("_BinkSetIO@4", {kIoOpen}) != 0) Fail("BinkSetIO failed");
    if (Call("_BinkSetSoundSystem@8", {kSoundSystemOpen, 0x1234}) != 1)
        Fail("game BINKSND sound system was not registered");
    const uint32_t selectedTrack = Allocate(4);
    W32(selectedTrack, 0);
    Call("_BinkSetSoundTrack@8", {1, selectedTrack});
    const uint32_t path = Allocate(32);
    constexpr char kPath[] = "\\movies\\bink_test.bik";
    std::memcpy(native::Ptr<void>(path), kPath, sizeof(kPath));
    const uint32_t pacingHandle = Call("_BinkOpen@8", {path, 0});
    if (!pacingHandle) Fail("valid Bink movie did not open for pacing test");
    if (Call("_BinkWait@4", {pacingHandle}) != 0) Fail("the first Bink frame was not ready immediately");
    Call("_BinkNextFrame@4", {pacingHandle});
    if (Call("_BinkWait@4", {pacingHandle}) != 1) Fail("BinkWait did not hold an early video frame");
    std::this_thread::sleep_for(std::chrono::milliseconds(100));
    if (Call("_BinkWait@4", {pacingHandle}) != 0) Fail("BinkWait did not release a due video frame");
    Call("_BinkClose@4", {pacingHandle});
    if (g_closed != 1) Fail("pacing-test movie IO close callback was not called");

    const uint32_t handle = Call("_BinkOpen@8", {path, 0});
    if (!handle) Fail("valid Bink movie did not reopen for full-stream test");
    const uint32_t width = ReadU32(handle + 0x00);
    const uint32_t height = ReadU32(handle + 0x04);
    const uint32_t frameCount = ReadU32(handle + 0x08);
    if (width < 16 || height < 16 || frameCount < 2) Fail("invalid Bink stream metadata");
    if (g_audioOpens < 2 || !g_lastSound) Fail("Bink audio stream did not open through the game sound callback");
    Call("_BinkSetVolume@12", {handle, 0, 32768});
    if (g_audio.at(g_lastSound).volume != 32768) Fail("BinkSetVolume did not reach the game sound callback");
    Call("_BinkSetSoundOnOff@8", {handle, 0});
    if (g_audio.at(g_lastSound).on != 0) Fail("BinkSetSoundOnOff did not mute the game sound callback");
    Call("_BinkSetSoundOnOff@8", {handle, 1});
    Call("_BinkPause@8", {handle, 1});
    if (g_audio.at(g_lastSound).paused != 1) Fail("BinkPause did not pause the game sound callback");
    Call("_BinkPause@8", {handle, 0});
    if (g_audio.at(g_lastSound).paused != 0) Fail("BinkPause did not resume the game sound callback");
    const uint32_t chromaWidth = (width + 1) / 2;
    const uint32_t chromaHeight = (height + 1) / 2;
    const uint32_t info = Allocate(sizeof(TestFrameBuffers));
    Call("_BinkGetFrameBuffersInfo@8", {handle, info});
    if (ReadU32(info) != 2 || ReadU32(info + 4) != width || ReadU32(info + 8) != height)
        Fail("Bink frame-buffer layout or dimensions are wrong");

    for (uint32_t slot = 0; slot < 2; ++slot) {
        const uint32_t planes = info + 0x18 + slot * 0x30;
        const uint32_t y = Allocate(width * height);
        const uint32_t cr = Allocate(chromaWidth * chromaHeight);
        const uint32_t cb = Allocate(chromaWidth * chromaHeight);
        W32(planes + 4, y); W32(planes + 8, width);
        W32(planes + 16, cr); W32(planes + 20, chromaWidth);
        W32(planes + 28, cb); W32(planes + 32, chromaWidth);
    }
    Call("_BinkRegisterFrameBuffers@8", {handle, info});
    if (Call("_BinkDoFrame@4", {handle}) != 0) Fail("first Bink frame did not decode");
    bool sawNonconstantFrame = false;
    auto isNonconstant = [width, height](uint32_t yAddress) {
        const uint8_t* pixels = native::Ptr<const uint8_t>(yAddress);
        const uint8_t first = pixels[0];
        return !std::all_of(pixels, pixels + width * height,
            [first](uint8_t value) { return value == first; });
    };
    sawNonconstantFrame = isNonconstant(ReadU32(info + 0x18 + 4));

    uint32_t decodedFrames = 1;
    for (uint32_t frame = 1; frame < frameCount; ++frame) {
        Call("_BinkNextFrame@4", {handle});
        if (Call("_BinkDoFrame@4", {handle}) != 0) Fail("Bink decoder stopped before the stream ended");
        if (frame < 8 && !sawNonconstantFrame) {
            const uint32_t slot = frame % 2;
            const uint32_t y = ReadU32(info + 0x18 + slot * 0x30 + 4);
            sawNonconstantFrame = isNonconstant(y);
        }
        ++decodedFrames;
    }
    if (!sawNonconstantFrame) Fail("decoded Bink video planes remained constant for the first frames");

    Call("_BinkClose@4", {handle});
    if (g_closed != 2) Fail("game movie IO close callback was not called");
    if (g_audioCloses != 2) Fail("BINKSND close callbacks were not called for both handles");
    if (!g_audioBytes || !g_audioNonzero) Fail("decoded movie audio was silent or never submitted");

    std::vector<uint8_t> validMovie = g_movie;
    g_movie.assign(12, 0);
    const uint32_t badHandle = Call("_BinkOpen@8", {path, 0});
    if (badHandle || g_closed != 3) Fail("invalid Bink input did not fail cleanly");
    g_movie.swap(validMovie);

    std::printf("PASS: %ux%u, all %u frames decoded, %llu PCM bytes submitted, non-silent audio, BinkWait pacing, sound controls, IO close and malformed-file fallback verified\n",
        width, height, decodedFrames, static_cast<unsigned long long>(g_audioBytes));
    return 0;
}
