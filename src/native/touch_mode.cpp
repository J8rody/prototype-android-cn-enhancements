// A separate JNI library keeps the accepted main/Bink/LSFG binaries intact.
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include "touch_mode_state.h"

namespace {
struct EngineSymbols {
    const std::atomic<float>* fps = nullptr;
    const uint32_t* lo = nullptr;
    const uint32_t* hi = nullptr;
    bool safeSnapshot = false;
};

EngineSymbols BindLoadedEngine() {
    // NOLOAD is essential: never load an unselected CPU variant just to look up its globals.
    void* library = dlopen("libmain_v80.so", RTLD_NOW | RTLD_NOLOAD);
    if (!library) library = dlopen("libmain.so", RTLD_NOW | RTLD_NOLOAD);
    if (!library) {
        __android_log_print(ANDROID_LOG_WARN, "protore", "touch auto mode: no loaded engine, using manual mode");
        return {};
    }
    EngineSymbols result;
    result.fps = static_cast<const std::atomic<float>*>(dlsym(library, "_ZN6native5g_fpsE"));
    result.lo = static_cast<const uint32_t*>(dlsym(library, "_ZN6native11g_engine_loE"));
    result.hi = static_cast<const uint32_t*>(dlsym(library, "_ZN6native11g_engine_hiE"));
    result.safeSnapshot = touch_mode::SafeSelfReadAvailable();
    __android_log_print(result.fps && result.lo && result.hi && result.safeSnapshot ? ANDROID_LOG_INFO : ANDROID_LOG_WARN,
            "protore", "touch auto mode: engine symbols %s, safe loading snapshot %s",
            result.fps && result.lo && result.hi ? "bound" : "unavailable", result.safeSnapshot ? "available" : "unavailable");
    // Keep the engine handle for the reader's lifetime. The process owns both libraries until exit.
    return result;
}

const EngineSymbols& Engine() {
    static const EngineSymbols engine = BindLoadedEngine();
    return engine;
}
} // namespace

extern "C" JNIEXPORT jboolean JNICALL Java_com_protore_game_EngineUiMode_isAvailable(JNIEnv*, jclass) {
    const EngineSymbols& engine = Engine();
    return engine.fps && engine.lo && engine.hi && engine.safeSnapshot ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL Java_com_protore_game_EngineUiMode_readMode(JNIEnv*, jclass) {
    const EngineSymbols& engine = Engine();
    touch_mode::UiSignals signals;
    const int mode = touch_mode::Read(engine.fps, engine.lo, engine.hi, touch_mode::kGuestBase, &signals);
    static std::atomic<bool> warned{false};
    if (mode == touch_mode::kUnknown && engine.fps && engine.fps->load() > 0 && !warned.exchange(true))
        __android_log_print(ANDROID_LOG_WARN, "protore", "touch auto mode: engine image/state unsupported, using manual mode");
    static std::atomic<uint32_t> previous{0xffffffffu};
    const uint32_t key = signals.Key() | uint32_t(mode + 1) << 14;
    if (previous.exchange(key) != key) __android_log_print(ANDROID_LOG_INFO, "protore",
            "touch auto mode: native=%s loading=%d letterbox=%d minimap=%d health=%d control=%d render_letterbox=%d bars_alpha=%.4f bars_size=%.4f transition=%d phase=%d screen=%d stream_wait=%d queued=%d button_hint=%d",
            mode == touch_mode::kMenu ? "menu" : mode == touch_mode::kGame ? "game"
                    : mode == touch_mode::kActionPrompt ? "action-prompt" : "unknown",
            signals.loading, signals.letterbox, signals.minimap, signals.health, signals.playerControl,
            signals.renderLetterbox, signals.barsOpacity, signals.barsSize,
            signals.transition, signals.transitionPhase, signals.transitionScreen, signals.streamWait, signals.queuedScreen,
            signals.buttonHint);
    return mode;
}
