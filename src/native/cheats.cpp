// Runtime-only single-player cheats. UI requests run in EngineService; motion/combat stay in engine callbacks.
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <atomic>
#include <array>
#include <chrono>
#include <cstdio>
#include <initializer_list>
#include <mutex>
#include <sys/uio.h>
#include <unistd.h>
#include <utility>
#include "../recomp/runtime.h"
#include "cheats_core.h"
#include "godmode_state.h"
#include "cheat_runtime.h"
#include "blue_layout_checks.h"
#include "split_speeds.h"
#include "split_speed_checks.h"

namespace {
constexpr uintptr_t kBase = 0x1000000000ull;
constexpr uint32_t kService = 0x7c85eb20, kUndamageable = 0x7c848060;
constexpr uint32_t kLuaManager = 0x7d284254, kLuaRun = 0x7c801ed0;
constexpr uint32_t kLuaTop = 0x7c62c1b0, kLuaSetTop = 0x7c62c1c0;
using Fn = void (*)(Ctx*);
using Lookup = Fn (*)(uint32_t);
struct Slot { uint32_t va; Fn fn; };
static_assert(sizeof(Slot) == 16 && offsetof(Slot, fn) == 8, "dispatch ABI");
struct Engine {
    void* library = nullptr;
    Slot* dispatchTable = nullptr;
    Lookup lookup = nullptr;
    Fn service = nullptr, undamageable = nullptr, run = nullptr, top = nullptr, setTop = nullptr;
    const uint32_t *lo = nullptr, *hi = nullptr;
    uint32_t (*allocate)(uint32_t) = nullptr;
    void (*release)(uint32_t) = nullptr;
} engine;
struct Request { int serial = 0, action = 0, value = 0; } pending;
std::mutex bindMutex, requestMutex;
std::atomic<int> binding{0}, desired{0}, active{0}, loaded{0}, capabilities{0}, lastSerial{0}, lastResult{0};
std::atomic<uint32_t> seenHealth{0};
cheats::GodModeState protection;
std::atomic<int64_t> pollUntil{0};
std::atomic<int64_t> boundAt{0},lastServiceAt{0};
std::atomic<uint32_t> serviceTicks{0};
std::atomic<bool> scanned{false};
int serial = 0;
std::atomic<bool> verified{false};

int64_t Now() {
    return std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
}
bool Read(uint32_t p, void* out, size_t n) {
    if (!p || uint64_t(p) + n > 0x80000000ull) return false;
    iovec local{out, n}, remote{reinterpret_cast<void*>(kBase + p), n};
    return process_vm_readv(getpid(), &local, 1, &remote, 1, 0) == ssize_t(n);
}
void Write32(uint32_t p, uint32_t v) {
    __atomic_store_n(reinterpret_cast<uint32_t*>(kBase + p), v, __ATOMIC_RELEASE);
}
bool Signature(uint32_t p, const uint8_t* expected, size_t n) {
    uint8_t bytes[32]{};
    return n <= sizeof(bytes) && Read(p, bytes, n) && !__builtin_memcmp(bytes, expected, n);
}
bool VerifyImage() {
    const uint8_t service[] = {0xe8,0xbb,0x89,0xfd,0xff,0x84,0xc0};
    const uint8_t undamageable[] = {0x8b,0x54,0x24,0x04,0x33,0xc0,0x38,0x42,0x0c,0x0f,0x95,0xc0,
        0x8d,0x44,0x00,0xff,0x01,0x41,0x20,0xc2,0x04,0x00};
    const uint8_t damageCheck[] = {0x83,0x7e,0x20,0x00,0x7e,0x13};
    const uint8_t manager[] = {0xa1,0x54,0x42,0x28,0x7d,0xc3};
    const uint8_t lua[] = {0x8b,0x41,0x0c,0x53,0x56,0x57,0x50,0xe8,0xd4,0xa2,0xe2,0xff};
    const uint8_t controllerConstruct[] = {0xc7,0x06,0x48,0xf3,0xe6,0x7c};
    const uint8_t controllerDispatch[] = {0x8b,0x5f,0x14,0x2b,0x5f,0x10,0x33,0xf6,0xc1,0xfb,0x02};
    const uint8_t entityConstruct[] = {0x56,0x8d,0x4e,0x20};
    return *engine.lo == cheats::kGuestImage && *engine.hi > 0x7d315a00
            && Signature(kService,service,sizeof(service)) && Signature(kUndamageable,undamageable,sizeof(undamageable))
            && Signature(0x7c8481c6,damageCheck,sizeof(damageCheck)) && Signature(0x7c7fefb0,manager,sizeof(manager))
            && Signature(kLuaRun,lua,sizeof(lua))
            && Signature(0x7c83aab7,controllerConstruct,sizeof(controllerConstruct))
            && Signature(0x7c839c65,controllerDispatch,sizeof(controllerDispatch))
            && Signature(0x7c7e1695,entityConstruct,sizeof(entityConstruct));
}
// A separate guest stack frame is essential: native::GuestCall would reuse the outer EngineService frame.
uint32_t Call(Ctx* parent, Fn fn, uint32_t self, std::initializer_list<uint32_t> args) {
    Ctx call{};
    call.esp = (parent->esp - 512) & ~15u;
    call.ecx = self; call.fs_base = parent->fs_base; call.fpu_cw = 0x027f;
    auto a = args.end();
    while (a != args.begin()) { call.esp -= 4; Write32(call.esp, *--a); }
    call.esp -= 4; Write32(call.esp, 0xfffffff0u);
    fn(&call);
    return call.eax;
}
// Scripts only contain our fixed commands. No path, console text or user-supplied Lua is accepted.
int Lua(Ctx* frame, const char* script) {
    uint32_t manager = 0, state = 0;
    if (!Read(kLuaManager,&manager,4) || !cheats::Heap(manager,0x100)
            || !Read(manager+12,&state,4) || !cheats::Heap(state,0x48)) return -2;
    uint32_t vtable = 0;
    if (!Read(manager,&vtable,4) || vtable!=0x7ce6b0e0) return -4;
    uint32_t before = Call(frame,engine.top,0,{state});
    if (before > 4096) return -4;
    const size_t n = __builtin_strlen(script);
    if (n > 1536 || frame->esp < 8192) return -4;
    uint32_t buffer = engine.allocate(uint32_t(n+1));
    if (!buffer) return -4;
    __builtin_memcpy(reinterpret_cast<void*>(kBase+buffer),script,n+1);
    uint32_t error = Call(frame,engine.run,manager,{state,buffer,uint32_t(n),0});
    engine.release(buffer);
    int result = -4;
    if (!error && Call(frame,engine.top,0,{state}) == before + 1) {
        uint32_t top = 0, tag = 0; float number = -4;
        if (Read(state+8,&top,4) && top >= 8 && Read(top-4,&tag,4) && tag == 3
                && Read(top-8,&number,4) && number >= -10 && number <= 65535) result = int(number);
    }
    Call(frame,engine.setTop,0,{state,before});
    return result;
}
const char* kProbe =
    "local n=1 "
    "if type(ep_AwardEP)=='function' then n=n+2 end "
    "if type(UnlockForMission)=='function' then n=n+4 end "
    "if type(woi_HACK_UnlockALLWeb)=='function' then n=n+8 end "
    "if type(fre_UnlockAllEvents)=='function' then n=n+16 end "
    "if type(scenario_PostEventString)=='function' then n=n+32 end "
    "if type(gameflow_TimeDilation)=='function' then n=n+64 end return n";
#include "cheat_extension.inc"
bool ChangeProtection(Ctx* frame,uint32_t health,bool enable) {
    uint32_t message=engine.allocate(16);
    if(!message)return false;
    const uint32_t fields[]={0x7cda950c,20,7,enable?1u:0u};
    __builtin_memcpy(reinterpret_cast<void*>(kBase+message),fields,sizeof(fields));
    Call(frame,engine.undamageable,health,{message});
    engine.release(message);
    return true;
}
int UpdateProtection(Ctx* frame,bool wanted,uint32_t health) {
    int result=protection.Update(wanted,health,Read,[frame](uint32_t target,bool enable){return ChangeProtection(frame,target,enable);});
    active.store(protection.Active(Read)?1:0);
    static int previous=-99,previousWanted=-1;
    if(result!=previous || int(wanted)!=previousWanted) {
        previous=result;previousWanted=int(wanted);
        __android_log_print(result>=0?ANDROID_LOG_INFO:ANDROID_LOG_WARN,"protore",
                "cheats: invulnerability wanted=%d active=%d result=%d counter=%d health=%08x",
                int(wanted),active.load(),result,protection.Counter(Read),protection.health());
    }
    return result;
}
int Execute(Ctx* frame, const Request& request) {
    if(request.action>=cheats::kTime)return ExecuteExtended(frame,request.action,request.value);
    if (request.action == 1 && request.value == 0) {
        int result=UpdateProtection(frame,false,seenHealth.load());
        if(result<0)return result;
        desired.store(0);return 0;
    }
    if (!loaded.load()) return -2;
    if (request.action == 1) {
        int result=UpdateProtection(frame,true,seenHealth.load());
        if(result!=1)return result;
        desired.store(1);return 0;
    }
    char script[512]{};
    switch (request.action) {
        case 2: __builtin_strcpy(script,"if type(ep_AwardEP)~='function' then return -3 end ep_AwardEP(30000) return 0"); break;
        case 3:
            if (request.value < 1 || request.value > 10) return -5;
            std::snprintf(script,sizeof(script),"if type(UnlockForMission)~='function' then return -3 end UnlockForMission('e0%dm00',true,true,true) return 0",request.value); break;
        case 4: __builtin_strcpy(script,"if type(woi_HACK_UnlockALLWeb)~='function' then return -3 end woi_HACK_UnlockALLWeb() return 0"); break;
        case 5: __builtin_strcpy(script,"if type(fre_UnlockAllEvents)~='function' then return -3 end fre_UnlockAllEvents() return 0"); break;
        case 6: __builtin_strcpy(script,"if type(scenario_PostEventString)~='function' then return -3 end scenario_PostEventString('HACK_ForceMissionComplete') return 0"); break;
        default: return -5;
    }
    return Lua(frame,script);
}
void Service(Ctx* ctx) {
    engine.service(ctx);
    serviceTicks.fetch_add(1,std::memory_order_relaxed);
    lastServiceAt.store(Now());
    static int64_t nextProbe = 0;
    static bool rejected = false;
    if (!verified && !rejected && *engine.lo && *engine.hi) {
        verified = VerifyImage(); rejected = !verified;
        __android_log_print(verified?ANDROID_LOG_INFO:ANDROID_LOG_ERROR,"protore","cheats: guest image %s",verified?"verified":"rejected");
        if (rejected) binding.store(-1);
    }
    if (!verified) return;
    if(!InstallExtension() && extensionReady.exchange(-1)!=-1)
        __android_log_print(ANDROID_LOG_ERROR,"protore","cheats: expansion layout/dispatch verification rejected; original cheats retained");
    VerifyBlueLayout();
    InstallSplitSpeeds();
    const int64_t now=Now();
    if (!desired.load() && !protection.ownsReference() && !ExtendedWanted() && now > pollUntil.load()) return;
    uint32_t health=cheats::SessionHealth(seenHealth.load(),Read);
    seenHealth.store(health);
    loaded.store(health?1:0);
    scanned.store(true);
    MaintainTime(ctx,health);
    if(SplitWanted())MaintainSplitState(health);
    if(desired.load() || protection.ownsReference())UpdateProtection(ctx,desired.load()!=0,health);
    else active.store(0);
    if (loaded.load() && now>=nextProbe && now<pollUntil.load()) {
        const int result=Lua(ctx,kProbe); capabilities.store((result>=0?result:1)|ExtensionCapabilities()); nextProbe=now+1500;
    }
    Request request;
    { std::lock_guard<std::mutex> lock(requestMutex); request=pending; pending={}; }
    if (request.serial) {
        const int result=Execute(ctx,request);
        lastResult.store(result); lastSerial.store(request.serial);
        __android_log_print(result==0?ANDROID_LOG_INFO:ANDROID_LOG_WARN,"protore",
                "cheats: request=%d action=%d value=%d result=%d active=%d",request.serial,request.action,request.value,result,active.load());
    }
    static int lastLoaded=-1,lastCaps=-1;
    if(lastLoaded!=loaded.load() || lastCaps!=capabilities.load()) {
        lastLoaded=loaded.load();lastCaps=capabilities.load();
        uint32_t count=0,root=0;Read(cheats::kPlayerCount,&count,4);Read(cheats::kPlayerControls,&root,4);
        __android_log_print(ANDROID_LOG_INFO,"protore",
                "cheats: player scan loaded=%d health=%08x players=%u controls=%08x caps=%d ticks=%u",
                lastLoaded,health,count,root,lastCaps,serviceTicks.load());
    }
}
bool Bind() {
    if (binding.load()) return binding.load()==1;
    std::lock_guard<std::mutex> lock(bindMutex);
    if (binding.load()) return binding.load()==1;
    // Select the running engine, rather than whichever CPU variant happens to be loaded first.
    void* lib=nullptr;
    const char* selected=nullptr;
    void* candidates[2]={dlopen("libmain.so",RTLD_NOW|RTLD_NOLOAD),dlopen("libmain_v80.so",RTLD_NOW|RTLD_NOLOAD)};
    const char* names[2]={"libmain.so","libmain_v80.so"};
    int count=(candidates[0]?1:0)+(candidates[1]?1:0);
    int best=0;
    for(int i=0;i<2;++i)if(candidates[i]) {
        auto* fps=static_cast<const std::atomic<float>*>(dlsym(candidates[i],"_ZN6native5g_fpsE"));
        auto* lo=static_cast<const uint32_t*>(dlsym(candidates[i],"_ZN6native11g_engine_loE"));
        int score=fps && fps->load(std::memory_order_acquire)>0 ? 3
                : lo && __atomic_load_n(lo,__ATOMIC_ACQUIRE)==cheats::kGuestImage ? 2 : count==1 ? 1 : 0;
        if(score>best) {
            lib=candidates[i];selected=names[i];best=score;
        }
    }
    for(void* candidate:candidates)if(candidate && candidate!=lib)dlclose(candidate);
    if (!lib) return false;
    engine.library=lib;
    engine.lookup=reinterpret_cast<Lookup>(dlsym(lib,"RecompLookup"));
    engine.lo=static_cast<const uint32_t*>(dlsym(lib,"_ZN6native11g_engine_loE"));
    engine.hi=static_cast<const uint32_t*>(dlsym(lib,"_ZN6native11g_engine_hiE"));
    engine.allocate=reinterpret_cast<uint32_t(*)(uint32_t)>(dlsym(lib,"_ZN6native9HeapAllocEj"));
    engine.release=reinterpret_cast<void(*)(uint32_t)>(dlsym(lib,"_ZN6native8HeapFreeEj"));
    if (!engine.lookup || !engine.lo || !engine.hi || !engine.allocate || !engine.release) { binding.store(-1);return false; }
    engine.service=engine.lookup(kService);engine.undamageable=engine.lookup(kUndamageable);
    engine.run=engine.lookup(kLuaRun);engine.top=engine.lookup(kLuaTop);engine.setTop=engine.lookup(kLuaSetTop);
    if (!engine.service || !engine.undamageable || !engine.run || !engine.top || !engine.setTop) {binding.store(-1);return false;}
    auto* code=reinterpret_cast<const uint32_t*>(engine.lookup);
    uintptr_t address=cheats::HashSlotAddress(reinterpret_cast<uintptr_t>(code),code);
    if (!address) {binding.store(-1);return false;}
    Slot* table=*reinterpret_cast<Slot**>(address);
    engine.dispatchTable=table;
    struct Hook {uint32_t va; Fn original, replacement; Slot* slot;};
    Hook hooks[]={{kService,engine.service,Service,nullptr}};
    for (auto& hook:hooks) {
        uint32_t h=cheats::Hash(hook.va);
        for (uint32_t n=0;n<(1u<<18);++n,h=(h+1)&0x3ffff) {
            if (!table[h].va) break;
            if(table[h].va==hook.va){hook.slot=&table[h];break;}
        }
        char symbol[20];std::snprintf(symbol,sizeof(symbol),"f_%08x",hook.va);
        if(!hook.slot || hook.slot->fn!=hook.original || dlsym(lib,symbol)!=reinterpret_cast<void*>(hook.original)) {binding.store(-1);return false;}
    }
    // Start with the game-thread hook. Optional virtual callbacks install only after guest-image verification.
    for(auto& hook:hooks) __atomic_store_n(&hook.slot->fn,hook.replacement,__ATOMIC_RELEASE);
    binding.store(1);
    boundAt.store(Now());
    __android_log_print(ANDROID_LOG_INFO,"protore","cheats: game-thread dispatch installed in %s (no code-page patch)",selected);
    return true;
}
}

extern "C" JNIEXPORT jintArray JNICALL Java_com_protore_game_CheatBridge_nativeSnapshot(JNIEnv* env,jclass) {
    Bind();int64_t now=Now();pollUntil.store(now+2500);
    int gate=0;
    if(binding.load()<0)gate=-1;
    else if(binding.load()==1) {
        if((!serviceTicks.load() && now-boundAt.load()>2500)
                || (lastServiceAt.load()>0 && now-lastServiceAt.load()>3000))gate=-2;
        else if(verified.load() && scanned.load())gate=loaded.load()?2:1;
    }
    static std::atomic<int> previousGate{-99};
    if(previousGate.exchange(gate)!=gate)__android_log_print(ANDROID_LOG_INFO,"protore",
            "cheats: UI gate=%d ticks=%u verified=%d loaded=%d",gate,serviceTicks.load(),verified.load(),loaded.load());
    auto runtime=RuntimeConfig();
    jint values[]={binding.load(),loaded.load(),desired.load(),active.load(),0,capabilities.load(),lastSerial.load(),lastResult.load(),gate,
        59,runtime.percent[0],runtime.percent[1],runtime.percent[2],runtime.percent[3],runtime.percent[4],runtime.percent[5],
        runtime.ammo,runtime.oneHit,int(motionObserved.load()),int(ammoObserved.load()),int(damageObserved.load()),extensionReady.load(),
        runtime.blue,int(blueObserved.load()),splitPercent[0].load(),splitPercent[1].load(),splitPercent[2].load(),
        splitReady.load(),int(splitObserved.load())};
    jintArray result=env->NewIntArray(29);if(result)env->SetIntArrayRegion(result,0,29,values);return result;
}
extern "C" JNIEXPORT void JNICALL Java_com_protore_game_CheatBridge_nativeInitialize(JNIEnv*,jclass) { Bind(); }
extern "C" JNIEXPORT jint JNICALL Java_com_protore_game_CheatBridge_nativeRequest(JNIEnv*,jclass,jint action,jint value) {
    if (!cheats::ValidRequest(action,value)) return -5;
    if(!Bind())return -1;
    std::lock_guard<std::mutex> lock(requestMutex);
    if(pending.serial)return -6;
    pollUntil.store(Now()+2500);
    pending={++serial,action,value};return serial;
}
