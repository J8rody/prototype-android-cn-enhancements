// Included inside cheats.cpp's private namespace after Lua(). All guest work stays on the engine thread.
std::atomic<int> runtimePercent[6]{{100},{100},{100},{100},{100},{100}};
std::atomic<int> infiniteAmmo{0},oneHit{0},extensionReady{0};
std::atomic<int> infiniteBlue{0},blueReady{0};
std::atomic<uint32_t> blueObserved{0};
std::atomic<uint32_t> motionObserved{0},ammoObserved{0},damageObserved{0};
std::atomic<uint32_t> playerIndex{0xffff};
struct ExtensionHook {uint32_t va=0;Fn original=nullptr;Slot* slot=nullptr;int kind=0;};
ExtensionHook extensionHooks[40];
size_t extensionCount=0;
int appliedTime=100;
uint32_t timePlayer=0;

cheats::RuntimeValues RuntimeConfig() {
    cheats::RuntimeValues values;
    for(int i=0;i<6;++i)values.percent[i]=runtimePercent[i].load(std::memory_order_relaxed);
    values.ammo=infiniteAmmo.load(std::memory_order_relaxed);values.oneHit=oneHit.load(std::memory_order_relaxed);
    values.blue=infiniteBlue.load(std::memory_order_relaxed);
    return values;
}
bool SplitWanted();
bool ExtendedWanted() {
    if(SplitWanted())return true;
    if(infiniteAmmo.load() || oneHit.load() || infiniteBlue.load())return true;
    for(auto& value:runtimePercent)if(value.load()!=100)return true;
    return false;
}
void WriteFloat(uint32_t p,float value) {uint32_t bits=0;__builtin_memcpy(&bits,&value,4);Write32(p,bits);}
void WriteByte(uint32_t p,uint8_t value) {__atomic_store_n(reinterpret_cast<uint8_t*>(kBase+p),value,__ATOMIC_RELEASE);}

#include "split_speed_extension.inc"

void MotionCall(Ctx* ctx,const ExtensionHook& hook) {
    const auto values=RuntimeConfig();
    bool changed=false;for(int i=1;i<6;++i)changed|=values.percent[i]!=100;
    if(!changed){hook.original(ctx);return;}
    uint32_t header[11]={},self=ctx->ecx;
    if(!Read(self,header,sizeof(header)) || (header[10]&0xffff)!=playerIndex.load()) {hook.original(ctx);return;}
    uint32_t table=header[0];
    const cheats::MotionLayout* spec=nullptr;unsigned index=0;
    for(const auto& layout:cheats::kMotionLayouts) {
        if(table==layout.actionTable){spec=&layout;break;}++index;
    }
    if(!spec || !values.MotionChanged(*spec) || !cheats::PlayerAction(self,*spec,seenHealth.load(),Read)) {
        hook.original(ctx);return;
    }
    bool begin=hook.va==spec->begin;
    if(!begin && hook.va!=spec->update){hook.original(ctx);return;}
    // A bounded per-thread scratch pool avoids editing a shared Track or allocating every rendered frame.
    // Original callbacks only borrow the Track for the duration of the call; the intrusive reference node
    // remains registered with the original Track and is restored before any action release can occur.
    static thread_local uint32_t scratch[8]{};
    static thread_local unsigned depth=0;
    uint32_t originalTrack=0,copy=0;uint8_t bytes[256]{};
    if(depth<8 && Read(self+0x1c,&originalTrack,4) && Read(originalTrack,bytes,spec->bytes)
            && cheats::ScaleTrack(*spec,values,begin,bytes)) {
        if(!scratch[depth])scratch[depth]=engine.allocate(sizeof(bytes));
        copy=scratch[depth];
        if(copy) {
            __builtin_memcpy(reinterpret_cast<void*>(kBase+copy),bytes,spec->bytes);
            Write32(self+0x1c,copy);++depth;
        }
    }
    hook.original(ctx);
    if(copy) {
        uint32_t current=0;
        if(Read(self+0x1c,&current,4) && current==copy)Write32(self+0x1c,originalTrack);
        --depth;
    }
    // Begin calculates charge/upgrade/momentum first. Scaling the resulting horizontal launch speed
    // covers JumpY's useSprintVelocity branch without applying the distance multiplier twice.
    if(begin && (ctx->eax&0xff) && cheats::PlayerAction(self,*spec,seenHealth.load(),Read)) {
        if(spec->kind==1) {
            float velocity[3]={};if(Read(self+0x30,velocity,4) && cheats::ScaleLaunch(spec->kind,values,velocity))
                WriteFloat(self+0x30,velocity[0]);
        } else if(spec->kind==2) {
            float velocity[3]={};
            if(Read(self+0x30,velocity,sizeof(velocity)) && cheats::ScaleLaunch(spec->kind,values,velocity)) {
                WriteFloat(self+0x30,velocity[0]);WriteFloat(self+0x34,velocity[1]);WriteFloat(self+0x38,velocity[2]);
            }
        }
    }
    const uint32_t bit=1u<<index;
    if(!(motionObserved.fetch_or(bit)&bit))__android_log_print(ANDROID_LOG_INFO,"protore",
            "cheats: motion callback observed class=%s phase=%s",spec->name,begin?"begin":"update");
}
void WeaponCall(Ctx* ctx,const ExtensionHook& hook) {
    if(!infiniteAmmo.load()){hook.original(ctx);return;}
    uint32_t self=ctx->ecx,message=0,header[3]={},before[2]={};uint8_t previous=0;
    bool relevant=hook.va==cheats::kGunFire;
    if(!relevant && Read(ctx->esp+4,&message,4) && Read(message,header,sizeof(header)))
        relevant=header[1]==0x22 && ((header[2]&0xffff)==4 || (header[2]&0xffff)==12);
    bool apply=relevant && cheats::ControlledWeapon(self,Read)
            && Read(self,before,sizeof(before)) && Read(self+0x59,&previous,1);
    if(apply)WriteByte(self+0x59,1);
    hook.original(ctx);
    if(apply) {
        uint32_t after[2]={};
        if(Read(self,after,sizeof(after)) && after[0]==before[0] && after[1]==before[1])WriteByte(self+0x59,previous);
        if(ammoObserved.fetch_add(1)==0)__android_log_print(ANDROID_LOG_INFO,"protore",
                "cheats: player infinite clip callback observed (query/fire/take; scoped flag)");
    }
}
void DamageCall(Ctx* ctx,const ExtensionHook& hook) {
    uint32_t message=0,self=ctx->ecx;float previous=0,boosted=0;
    bool haveMessage=(oneHit.load() || infiniteBlue.load()) && Read(ctx->esp+4,&message,4);
    cheats::BlueOverride blue;
    if(haveMessage && infiniteBlue.load() && blueReady.load()==1)blue.Begin(self,message,Read,WriteFloat);
    bool apply=oneHit.load() && haveMessage
            && cheats::PlayerDamage(ctx->ecx,message,Read,previous,boosted);
    if(apply)WriteFloat(message+12,boosted);
    hook.original(ctx);
    if(blue.Finish(Read,WriteFloat,WriteByte) && blueObserved.fetch_add(1)==0)__android_log_print(ANDROID_LOG_INFO,"protore",
            "cheats: unlimited Devastator resource callback observed; no direct health/HUD change");
    if(apply) {
        WriteFloat(message+12,previous);
        if(damageObserved.fetch_add(1)==0)__android_log_print(ANDROID_LOG_INFO,"protore",
                "cheats: player-originated hit boosted through original health handler");
    }
}
void ExtensionCall(Ctx* ctx,size_t index) {
    const auto& hook=extensionHooks[index];
    if(!extensionReady.load(std::memory_order_acquire)){hook.original(ctx);return;}
    if(hook.kind==1)MotionCall(ctx,hook);
    else if(hook.kind==2)WeaponCall(ctx,hook);
    else if(hook.kind==4)SplitSpeedCall(ctx,hook);
    else DamageCall(ctx,hook);
}
template<size_t I> void ExtensionCallback(Ctx* ctx){ExtensionCall(ctx,I);}
template<size_t... I> constexpr std::array<Fn,sizeof...(I)> ExtensionCallbacks(std::index_sequence<I...>) {
    return {{ExtensionCallback<I>...}};
}
constexpr auto extensionCallbacks=ExtensionCallbacks(std::make_index_sequence<40>{});
Slot* DispatchSlot(uint32_t va) {
    uint32_t h=cheats::Hash(va);
    for(uint32_t n=0;n<(1u<<18);++n,h=(h+1)&0x3ffff) {
        Slot* slot=engine.dispatchTable+h;
        if(slot->va==va)return slot;
        if(!slot->va)break;
    }
    return nullptr;
}
bool AddExtensionHook(uint32_t va,int kind) {
    for(size_t i=0;i<extensionCount;++i)if(extensionHooks[i].va==va)return extensionHooks[i].kind==kind;
    if(extensionCount>=40)return false;
    Fn fn=engine.lookup(va);Slot* slot=DispatchSlot(va);
    char symbol[20];std::snprintf(symbol,sizeof(symbol),"f_%08x",va);
    if(!fn || !slot || slot->fn!=fn || dlsym(engine.library,symbol)!=reinterpret_cast<void*>(fn))return false;
    extensionHooks[extensionCount++]={va,fn,slot,kind};return true;
}
bool InstallExtension() {
    static bool attempted=false;
    if(attempted)return extensionReady.load()==1;
    attempted=true;
    for(const auto& check:cheats::kLayoutChecks)
        if(!Signature(check.address,check.bytes,check.count))return false;
    for(const auto& spec:cheats::kMotionLayouts) {
        uint32_t begin=0,update=0;
        if(!Read(spec.actionTable+20,&begin,4) || begin!=spec.begin
                || !Read(spec.actionTable+28,&update,4) || update!=spec.update
                || !AddExtensionHook(begin,1) || !AddExtensionHook(update,1))return false;
    }
    for(const auto& spec:cheats::kWeaponLayouts) {
        uint32_t entry=0;if(!Read(spec.table+24,&entry,4) || entry!=spec.message || !AddExtensionHook(entry,2))return false;
    }
    if(!AddExtensionHook(cheats::kGunFire,2))return false;
    for(const auto& spec:cheats::kHealthLayouts) {
        uint32_t entry=0;if(!Read(spec.table+24,&entry,4) || entry!=spec.message || !AddExtensionHook(entry,3))return false;
    }
    // Publish complete records before atomically replacing any entries. No executable pages are patched.
    extensionReady.store(1,std::memory_order_release);
    for(size_t i=0;i<extensionCount;++i)__atomic_store_n(&extensionHooks[i].slot->fn,extensionCallbacks[i],__ATOMIC_RELEASE);
    __android_log_print(ANDROID_LOG_INFO,"protore","cheats: expansion installed %zu verified virtual-entry callbacks",extensionCount);
    return true;
}
void VerifyBlueLayout() {
    if(blueReady.load() || extensionReady.load()!=1)return;
    bool valid=true;for(const auto& check:cheats::kBlueChecks)
        valid=valid && Signature(check.address,check.bytes,check.count);
    blueReady.store(valid?1:-1);
    __android_log_print(valid?ANDROID_LOG_INFO:ANDROID_LOG_ERROR,"protore","cheats: Devastator no-cost layout %s",valid?"verified":"rejected");
}
void InstallSplitSpeeds() {
    if(splitReady.load() || extensionReady.load()!=1)return;
    bool valid=true;for(const auto& check:cheats::kSplitSpeedChecks)
        valid=valid && Signature(check.address,check.bytes,check.count);
    const size_t before=extensionCount;
    valid=valid && AddExtensionHook(cheats::kPoseUpdate,4) && AddExtensionHook(cheats::kFallUpdate,4);
    if(!valid){extensionCount=before;splitReady.store(-1);}
    else {
        splitReady.store(1,std::memory_order_release);
        for(size_t i=before;i<extensionCount;++i)__atomic_store_n(&extensionHooks[i].slot->fn,extensionCallbacks[i],__ATOMIC_RELEASE);
    }
    __android_log_print(valid?ANDROID_LOG_INFO:ANDROID_LOG_ERROR,"protore",
            "cheats: separate attack/glide/fall layout %s; entity clock unchanged",valid?"verified":"rejected");
}
int ExtensionCapabilities() {
    return (extensionReady.load()==1?0x7f80:0)|(blueReady.load()==1?0x8000:0)|(splitReady.load()==1?0x70000:0);
}
int SetTime(Ctx* ctx,int percent) {
    char script[160];std::snprintf(script,sizeof(script),
            "if type(gameflow_TimeDilation)~='function' then return -3 end gameflow_TimeDilation(%d/100) return 0",percent);
    int result=Lua(ctx,script);
    if(result==0){runtimePercent[0].store(percent);appliedTime=percent;}
    return result;
}
int ExecuteExtended(Ctx* ctx,int action,int value) {
    if(action==cheats::kReset) {
        // Clear reversible motion/battle settings even if the Lua time command is temporarily unavailable.
        int result=0;if(appliedTime!=100)result=SetTime(ctx,100);
        for(int i=1;i<6;++i)runtimePercent[i].store(100);
        for(auto& value:splitPercent)value.store(100);
        infiniteAmmo.store(0);oneHit.store(0);infiniteBlue.store(0);return result;
    }
    if(!loaded.load())return -2;
    if(action==cheats::kTime)return SetTime(ctx,value);
    if(extensionReady.load()!=1)return -3;
    if(action>=cheats::kAttackSpeed && action<=cheats::kFallSpeed) {
        if(splitReady.load()!=1)return -3;
        MaintainSplitState(seenHealth.load());
        splitPercent[action-cheats::kAttackSpeed].store(value);return 0;
    }
    if(action>=cheats::kMove && action<=cheats::kWallDistance)runtimePercent[action-cheats::kTime].store(value);
    else if(action==cheats::kAmmo)infiniteAmmo.store(value);
    else if(action==cheats::kOneHit)oneHit.store(value);
    else if(action==cheats::kBlue) {if(blueReady.load()!=1)return -3;infiniteBlue.store(value);}
    else return -5;
    return 0;
}
void MaintainTime(Ctx* ctx,uint32_t health) {
    uint32_t player=cheats::CurrentPlayer(health,Read);
    uint16_t index=0xffff;if(player)Read(player+0x58,&index,2);playerIndex.store(index);
    if(player && player!=timePlayer) {
        timePlayer=player;
        if(runtimePercent[0].load()!=100)SetTime(ctx,runtimePercent[0].load());
    } else if(!health)timePlayer=0;
}
