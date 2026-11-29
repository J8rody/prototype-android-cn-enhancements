#include "../cheat_runtime.h"
extern "C" { int _fltused=0; }
namespace {
struct Block {uint32_t address,size;uint8_t bytes[512];} blocks[14];
int checks=0;
void Zero(void* p,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(p)[i]=0;}
void Copy(void* out,const void* in,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(out)[i]=static_cast<const uint8_t*>(in)[i];}
bool Equal(const void* a,const void* b,size_t n){for(size_t i=0;i<n;++i)if(static_cast<const uint8_t*>(a)[i]!=static_cast<const uint8_t*>(b)[i])return false;return true;}
void Put(int i,uint32_t p,uint32_t n){blocks[i].address=p;blocks[i].size=n;Zero(blocks[i].bytes,sizeof(blocks[i].bytes));}
bool Read(uint32_t p,void* out,size_t n){for(auto& b:blocks)if(p>=b.address&&uint64_t(p)+n<=uint64_t(b.address)+b.size){Copy(out,b.bytes+(p-b.address),n);return true;}return false;}
void Set(int b,unsigned o,uint32_t v){Copy(blocks[b].bytes+o,&v,4);}
void Float(int b,unsigned o,float v){Copy(blocks[b].bytes+o,&v,4);}
float At(const uint8_t* b,unsigned o){float value=0;Copy(&value,b+o,4);return value;}
void Session(){
    Put(0,cheats::kPlayerCount,4);Set(0,0,1);
    Put(1,cheats::kPlayerControls,4);Set(1,0,0x1000000);
    Put(2,cheats::kEntities,4);Set(2,0,0x2000000);
    Put(3,0x1000000,0xe0);Set(3,0,0x10000);Set(3,16,1);
    Put(4,0x2000000,32);Set(4,0,0x3000000);Set(4,4,1);Set(4,8,0x3100000);Set(4,12,1);Set(4,16,0x3200000);Set(4,20,1);
    Put(5,0x3000000,0x60);Set(5,0x58,0);
    Put(6,0x4000000,0x28);Set(6,0,cheats::kHealthVtable);Set(6,4,0x3000000);
    Put(7,0x3100000,0x60);Set(7,0x58,1);
    Put(8,0x3200000,0x60);Set(8,0x58,2);
    Put(9,0x5000000,0x100);Put(10,0x5100000,0x100);
    Put(11,0x6000000,0x90);Set(11,0,cheats::kWeaponLayouts[0].table);Set(11,4,0x3100000);Set(11,0x18,0x10000);
    Put(12,0x7000000,0x50);Set(12,0,0x7cd97cd4);Set(12,4,20);Set(12,8,0x1111000b);Float(12,12,30);Set(12,0x2c,0x10000);
    Put(13,0x7100000,0x28);Set(13,0,cheats::kHealthLayouts[0].table);Set(13,4,0x3100000);Float(13,12,100);Float(13,20,200);
}
#define CHECK(condition) do {++checks;if(!(condition))return __LINE__;} while(0)
}
extern "C" void* memcpy(void* dst,const void* src,size_t n){Copy(dst,src,n);return dst;}
extern "C" void* memset(void* dst,int value,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(dst)[i]=uint8_t(value);return dst;}
extern "C" __declspec(dllexport) int getCheckCount(){return checks;}
extern "C" __declspec(dllexport) int runTests(){
    checks=0;
    for(int action=7;action<=12;++action) {
        CHECK(cheats::ValidRequest(action,100));CHECK(!cheats::ValidRequest(action,0));
        CHECK(!cheats::ValidRequest(action,501));CHECK(!cheats::ValidRequest(action,101));
        CHECK(cheats::ValidRequest(action,action==7?20:50));CHECK(cheats::ValidRequest(action,action==7?300:500));
    }
    int toggles[]={1,13,14};
    for(int action:toggles){CHECK(cheats::ValidRequest(action,0));CHECK(cheats::ValidRequest(action,1));CHECK(!cheats::ValidRequest(action,2));}
    CHECK(cheats::ValidRequest(15,0));CHECK(!cheats::ValidRequest(15,1));CHECK(!cheats::ValidRequest(20,0));
    cheats::RuntimeValues launch;launch.percent[cheats::kWallHeight-cheats::kTime]=400;launch.percent[cheats::kWallDistance-cheats::kTime]=300;
    float velocity[3]={10,20,-5};CHECK(cheats::ScaleLaunch(2,launch,velocity));
    CHECK(velocity[0]==30&&velocity[1]==80&&velocity[2]==-15);
    CHECK(velocity[1]*velocity[1]/(2*32)==4*(20*20/(2*8)));CHECK(2*velocity[1]/32==2*20/8);
    launch.percent[cheats::kJumpDistance-cheats::kTime]=500;velocity[0]=10;
    CHECK(cheats::ScaleLaunch(1,launch,velocity));CHECK(velocity[0]==50);CHECK(!cheats::ScaleLaunch(3,launch,velocity));
    uint8_t original[256]={},scaled[256]={};
    for(const auto& spec:cheats::kMotionLayouts) {
        Zero(original,sizeof(original));for(unsigned i=0;i<spec.count;++i){float value=10+float(i);Copy(original+spec.fields[i].offset,&value,4);}
        Copy(scaled,original,sizeof(original));cheats::RuntimeValues normal;
        CHECK(!normal.MotionChanged(spec));CHECK(!cheats::ScaleTrack(spec,normal,false,scaled));CHECK(Equal(scaled,original,sizeof(original)));
        cheats::RuntimeValues altered;for(int i=1;i<6;++i)altered.percent[i]=200;
        CHECK(altered.MotionChanged(spec));CHECK(cheats::ScaleTrack(spec,altered,false,scaled));
        for(unsigned i=0;i<spec.count;++i)CHECK(At(scaled,spec.fields[i].offset)==At(original,spec.fields[i].offset)*2);
        CHECK(Equal(original+spec.bytes,scaled+spec.bytes,sizeof(original)-spec.bytes));
        Copy(scaled,original,sizeof(original));CHECK(cheats::ScaleTrack(spec,altered,false,scaled)); // never scale a previous copy
        CHECK(At(scaled,spec.fields[0].offset)==20);
        float sentinel=-1;Copy(scaled+spec.fields[0].offset,&sentinel,4);cheats::ScaleTrack(spec,altered,false,scaled);
        CHECK(At(scaled,spec.fields[0].offset)==-1);
        Session();Set(9,0,spec.actionTable);Set(9,0x1c,0x5100000);Set(9,0x28,0x10000);Set(10,0,spec.trackTable);
        CHECK(cheats::PlayerAction(0x5000000,spec,0x4000000,Read));
        Set(9,0x28,0x10001);CHECK(!cheats::PlayerAction(0x5000000,spec,0x4000000,Read));
        Set(9,0x28,0x20000);CHECK(!cheats::PlayerAction(0x5000000,spec,0x4000000,Read));
        Set(9,0x28,0x10000);Set(10,0,spec.trackTable+4);CHECK(!cheats::PlayerAction(0x5000000,spec,0x4000000,Read));
    }
    Session();CHECK(cheats::ControlledWeapon(0x6000000,Read));
    Set(11,0x18,0x10001);CHECK(!cheats::ControlledWeapon(0x6000000,Read));
    Set(11,0x18,0x20000);CHECK(!cheats::ControlledWeapon(0x6000000,Read));
    Set(3,4,0x10002);Set(3,16,2);Set(11,0x18,0x10002);CHECK(cheats::ControlledWeapon(0x6000000,Read));
    Set(11,0,0x7c000000);CHECK(!cheats::ControlledWeapon(0x6000000,Read));
    Session();float old=0,boost=0;
    CHECK(cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));CHECK(old==30&&boost==2000000);
    CHECK(At(blocks[13].bytes,12)==100); // classification does not write the target's health
    Set(12,0x2c,0x10001);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Set(12,0x2c,0x20000);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Set(12,0x2c,0x10000);Set(13,4,0x3000000);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Set(13,4,0x3100000);Set(12,8,11);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Set(12,8,0x1111000b);Float(12,12,0);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Float(12,12,30);Float(13,12,0);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Float(13,12,100);Set(13,0,0x7c000000);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Session();Set(3,4,0x10002);Set(3,16,2);Set(12,0x2c,0x10002);
    CHECK(cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    Set(13,4,0x3200000);CHECK(!cheats::PlayerDamage(0x7100000,0x7000000,Read,old,boost));
    CHECK(!cheats::Finite(__builtin_nanf("")));CHECK(!cheats::Finite(__builtin_inff()));
    return 0;
}
