// Host simulation executes the production RadarAdvance body. Guest CPU calls and logs are recorded doubles.
#include "../radar_position.h"
#include "../cheats_core.h"
namespace std {
enum memory_order {memory_order_acquire};
template<class T> struct atomic {T v;constexpr atomic(T x):v(x){}T load()const{return v;}T load(memory_order)const{return v;}void store(T x){v=x;}T exchange(T x){T old=v;v=x;return old;}};
}
extern "C" {int _fltused=0;}
extern "C" void* memcpy(void* a,const void* b,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=static_cast<const uint8_t*>(b)[i];return a;}
extern "C" void* memset(void* a,int v,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=uint8_t(v);return a;}
extern "C" size_t strlen(const char* value){size_t n=0;while(value[n])++n;return n;}
namespace {
constexpr uint32_t heap=0x01000000;
uint8_t memory[8192]={};uintptr_t kBase=reinterpret_cast<uintptr_t>(memory)-heap;
struct Ctx {uint32_t ecx,esp,eax;};using Fn=void(*)(Ctx*);
struct ExtensionHook {Fn original;};
int checks=0,originals=0,getCalls=0,setCalls=0,badCalls=0,allocations=0,logs=0;bool done=false,missing=false,ignored=false,reenter=false;
double coordinates[8]={};
const char* leaves[]={"minimapHUD._x","minimapHUD._y","awarenessHUD._x","awarenessHUD._y","perceptionHUD._x","perceptionHUD._y","healthHUD._x","healthHUD._y"};
bool Eq(const char* a,const char* b){while(*a&&*a==*b){++a;++b;}return *a==*b;}
bool Read(uint32_t p,void* out,size_t n){if(p<heap||uint64_t(p)+n>heap+sizeof(memory))return false;memcpy(out,memory+p-heap,n);return true;}
uint32_t Allocate(uint32_t size){++allocations;return size==256?heap+4096:0;}
struct {uint32_t(*allocate)(uint32_t)=Allocate;}engine;
int64_t Now(){return 100000;}
constexpr int ANDROID_LOG_INFO=4,ANDROID_LOG_WARN=5;
int __android_log_print(int,const char*,const char*,...){++logs;return 0;}
void FakeGet(Ctx*){}void FakeSet(Ctx*){}
template<size_t N> uint32_t Call(Ctx*,Fn fn,uint32_t movie,const uint32_t(&args)[N]){
    if(!done||movie!=heap){++badCalls;return 0;}
    bool get=fn==FakeGet;get?++getCalls:++setCalls;
    if((get&&N!=2)||(!get&&(fn!=FakeSet||N!=3||args[2]!=0))){++badCalls;return 0;}
    const char* path=reinterpret_cast<const char*>(kBase+args[get?1:0]);
    int index=-1;for(int i=0;i<8;++i){char p[112];radar::Path(p,"_root.mcAnchor.",leaves[i]);if(Eq(p,path)){index=i;break;}}
    if(index<0||missing)return 0;
    auto* value=reinterpret_cast<radar::NumberValue*>(kBase+args[get?0:1]);
    if(get){*value=radar::NumberValue{};value->number=coordinates[index];}
    else {if(index>=6||value->type!=3){++badCalls;return 0;}if(!ignored)coordinates[index]=value->number;}
    return 1;
}
// Single-thread host harness: storage duration only; Android TLS/concurrency remains device-unverified.
#define thread_local
#include "../radar_extension.inc"
#undef thread_local
void Original(Ctx* ctx){++originals;done=true;if(reenter){reenter=false;ExtensionHook h{Original};Ctx nested=*ctx;RadarAdvance(&nested,h);}ctx->ecx=123;ctx->eax=77;ctx->esp+=12;}
void Reset(){
    memset(memory,0,sizeof(memory));uint32_t table=radar::kMovieRootTable,level=heap+3072;
    memcpy(memory,&table,4);memcpy(memory+0x24,&level,4);
    const double values[]={169.45,592,266.1,533.15,101.8,463.25,62.85,37.25};for(int i=0;i<8;++i)coordinates[i]=values[i];
    originals=getCalls=setCalls=badCalls=0;done=missing=ignored=reenter=false;radarReady.store(1);radarMode.store(1);radarGet=FakeGet;radarSet=FakeSet;
}
int Invoke(){Ctx ctx{heap,heap+7168,0};ExtensionHook h{Original};RadarAdvance(&ctx,h);return ctx.eax==77&&ctx.ecx==123&&ctx.esp==heap+7180;}
#define CHECK(c) do{++checks;if(!(c))return __LINE__;}while(0)
}
extern "C" __declspec(dllexport) int getCheckCount(){return checks;}
extern "C" __declspec(dllexport) int runTests(){
    checks=0;Reset();CHECK(Invoke());CHECK(originals==1&&badCalls==0);CHECK(setCalls>0&&coordinates[1]==230);CHECK(coordinates[6]==62.85&&coordinates[7]==37.25);CHECK(allocations==1);
    int writes=setCalls;CHECK(Invoke());CHECK(setCalls==writes&&allocations==1);
    radarMode.store(2);CHECK(Invoke());CHECK(coordinates[1]==139);CHECK(coordinates[0]>1133.75&&coordinates[0]<1133.76);
    Reset();radarMode.store(0);CHECK(Invoke());CHECK(originals==1&&getCalls==0&&setCalls==0);
    Reset();radarReady.store(0);CHECK(Invoke());CHECK(originals==1&&getCalls==0&&setCalls==0);
    Reset();missing=true;CHECK(Invoke());CHECK(getCalls>0&&setCalls==0&&coordinates[1]==592);
    Reset();ignored=true;CHECK(Invoke());CHECK(setCalls>0&&coordinates[1]==592);
    Reset();memory[0]=0;CHECK(Invoke());CHECK(originals==1&&getCalls==0&&setCalls==0);
    Reset();reenter=true;CHECK(Invoke());CHECK(originals==2&&badCalls==0&&coordinates[1]==230);
    return 0;
}
