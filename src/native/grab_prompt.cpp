#include <android/log.h>
#include <atomic>
#include <cstdio>
#include <dlfcn.h>
#include <initializer_list>
#include <jni.h>
#include <sys/uio.h>
#include <unistd.h>
#include "grab_prompt_state.h"

namespace {
constexpr uintptr_t kGuestBase = 0x1000000000ull;
struct Engine {
    const std::atomic<float>* fps = nullptr;
    const uint32_t *lo = nullptr, *hi = nullptr;
    void (*log)(const char*, ...) = nullptr;
} engine;
void Report(const char* message) {
    // Use the selected host's existing locked logger, so diagnostics survive without an ADB connection.
    if (engine.log) engine.log("%s", message);
    else __android_log_print(ANDROID_LOG_INFO, "protore", "%s", message);
}
bool SafeRead(uint32_t at, void* destination, size_t bytes) {
    if (at < 0x10000 || uint64_t(at) + bytes > 0x80000000ull) return false;
    iovec local{destination,bytes}, remote{reinterpret_cast<void*>(kGuestBase + at),bytes};
    return process_vm_readv(getpid(), &local, 1, &remote, 1, 0) == ssize_t(bytes);
}
bool Bind() {
    if (engine.fps) return true;
    // Retry until a running variant exists; never dlopen an unselected engine.
    for (const char* name : {"libmain.so","libmain_v80.so"}) {
        void* library = dlopen(name, RTLD_NOW | RTLD_NOLOAD);
        if (!library) continue;
        Engine candidate;
        candidate.fps = static_cast<const std::atomic<float>*>(dlsym(library, "_ZN6native5g_fpsE"));
        candidate.lo = static_cast<const uint32_t*>(dlsym(library, "_ZN6native11g_engine_loE"));
        candidate.hi = static_cast<const uint32_t*>(dlsym(library, "_ZN6native11g_engine_hiE"));
        candidate.log = reinterpret_cast<void(*)(const char*, ...)>(dlsym(library, "_ZN6native3LogEPKcz"));
        if (candidate.fps && candidate.lo && candidate.hi && candidate.fps->load(std::memory_order_acquire) > 0) {
            engine = candidate; // Reader is called only by the Android UI thread. Keep the engine handle.
            char message[160];
            std::snprintf(message, sizeof(message), "grab prompt: bound %s (independent observer, persistent_log=%d)", name, engine.log ? 1 : 0);
            Report(message);
            return true;
        }
        dlclose(library);
    }
    return false;
}
}
extern "C" JNIEXPORT jint JNICALL Java_com_protore_game_EngineGrabPrompt_nativeRead(JNIEnv*, jclass) {
    grab_prompt::Observation observed;
    int signal = grab_prompt::kUnknown;
    if (Bind() && engine.fps->load(std::memory_order_acquire) > 0) {
        signal = grab_prompt::Read(SafeRead, *engine.lo, *engine.hi, observed);
    }
    static int lastSignal = -99, lastReason = -99, lastAction = -99, lastVisible = -99;
    if (lastSignal != signal || lastReason != observed.reason || lastAction != observed.action || lastVisible != observed.visible) {
        lastSignal = signal; lastReason = observed.reason; lastAction = observed.action; lastVisible = observed.visible;
        char message[768];
        std::snprintf(message, sizeof(message),
                "grab prompt: signal=%d reason=%s root=%08x hint=%08x action=%d visible=%d enabled=%d hide=%d dirty=%d frontend=%d loading=%d key=[%s] text=[%s]",
                signal, grab_prompt::ReasonName(observed.reason), observed.root, observed.hint, observed.action,
                observed.visible, observed.requested, observed.hide, observed.dirty, observed.frontend, observed.loading, observed.key, observed.text);
        Report(message);
    }
    return signal;
}
