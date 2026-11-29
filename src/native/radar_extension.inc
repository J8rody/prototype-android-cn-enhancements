// Runs after the original GFx Advance on its own UI/render thread. RCF/GFX resources stay on disk untouched.
std::atomic<int> radarReady{0};
std::atomic<int> radarMode{-1};
Fn radarGet=nullptr,radarSet=nullptr;
void RadarAdvance(Ctx* ctx,const ExtensionHook& hook) {
    static thread_local bool busy=false;
    int mode=radarMode.load();
    if(radarReady.load(std::memory_order_acquire)!=1 || mode<=0 || busy){hook.original(ctx);return;}
    busy=true;uint32_t movie=ctx->ecx;
    static std::atomic<bool> entered{false};
    if(!entered.exchange(true))__android_log_print(ANDROID_LOG_INFO,"protore",
            "radar: actual GFx Advance callback entered; requested position=%d movie=%08x",mode,movie);
    hook.original(ctx);
    uint32_t table=0,level=0;
    if(ctx->esp<16384 || !cheats::Heap(movie,0xac0) || !Read(movie,&table,4) || table!=radar::kMovieRootTable
            || !Read(movie+0x24,&level,4) || !cheats::Heap(level,4)){
        static std::atomic<bool> rejected{false};
        if(!rejected.exchange(true))__android_log_print(ANDROID_LOG_INFO,"protore",
                "radar: movie state not ready table=%08x level=%08x",table,level);
        busy=false;return;
    }
    static thread_local uint32_t scratch=0;
    if(!scratch)scratch=engine.allocate(256);
    if(!cheats::Heap(scratch,256)){busy=false;return;}
    auto path=[buffer=scratch](const char* name) {
        size_t n=__builtin_strlen(name);if(n>=128)return false;
        __builtin_memcpy(reinterpret_cast<void*>(kBase+buffer),name,n+1);return true;
    };
    auto get=[&](const char* name,double& number) {
        if(!path(name))return false;
        radar::NumberValue value{};value.type=0;
        __builtin_memcpy(reinterpret_cast<void*>(kBase+scratch+160),&value,sizeof(value));
        if(!(Call(ctx,radarGet,movie,{scratch+160,scratch})&0xff))return false;
        __builtin_memcpy(&value,reinterpret_cast<void*>(kBase+scratch+160),sizeof(value));
        if(value.type!=3 || !radar::Finite(value.number))return false;
        number=value.number;return true;
    };
    auto set=[&](const char* name,double number) {
        if(!radar::Finite(number)||!path(name))return false;
        radar::NumberValue value{};value.number=number;
        __builtin_memcpy(reinterpret_cast<void*>(kBase+scratch+160),&value,sizeof(value));
        return (Call(ctx,radarSet,movie,{scratch,scratch+160,0})&0xff)!=0;
    };
    const char* root=nullptr;
    int result=radar::Apply(mode,get,set,&root);
    static std::atomic<bool> observed{false},warned{false};
    if(result>=0 && !observed.exchange(true))__android_log_print(ANDROID_LOG_INFO,"protore",
            "radar: verified position=%d changed=%d HUD root='%s'; live health anchor, RCF unchanged",mode,result,root?root:"?");
    if(result<=-2 && !warned.exchange(true))__android_log_print(ANDROID_LOG_WARN,"protore",
            "radar: runtime coordinate update failed (%d); no resource file was changed",result);
    static std::atomic<int64_t> nextProbeLog{0};
    if(result==-1 && Now()>=nextProbeLog.load()) {
        nextProbeLog.store(Now()+10000);
        __android_log_print(ANDROID_LOG_INFO,"protore","radar: probing UI movies; no complete radar/health root yet, movie=%08x",movie);
    }
    busy=false;
}
