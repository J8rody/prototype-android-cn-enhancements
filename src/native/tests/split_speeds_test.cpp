#include "../split_speeds.h"
extern "C" {int _fltused=0;}
namespace {
struct Block{uint32_t at,size;uint8_t bytes[512];}blocks[12];int checks=0;
void Copy(void* a,const void* b,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=static_cast<const uint8_t*>(b)[i];}
bool Read(uint32_t p,void* out,size_t n){for(auto& b:blocks)if(p>=b.at&&uint64_t(p)+n<=uint64_t(b.at)+b.size){Copy(out,b.bytes+p-b.at,n);return true;}return false;}
void Set(unsigned b,unsigned o,uint32_t v){Copy(blocks[b].bytes+o,&v,4);}
void Float(unsigned b,unsigned o,float v){Copy(blocks[b].bytes+o,&v,4);}
void Session(){
    uint32_t at[]={cheats::kPlayerCount,cheats::kPlayerControls,cheats::kEntities,0x1000000,0x2000000,
                   0x3000000,0x4000000,0x5000000,0x6000000,0x7000000,0x8000000,0x9000000};
    for(unsigned i=0;i<12;++i){blocks[i].at=at[i];blocks[i].size=i<3?4:512;for(auto& v:blocks[i].bytes)v=0;}
    Set(0,0,1);Set(1,0,0x1000000);Set(2,0,0x2000000);Set(3,0,0x10000);Set(3,16,1);
    Set(4,0,0x3000000);Set(4,4,1);Set(5,0x58,0);Set(5,0x20,cheats::kControllerVtable);Set(5,0x24,0x3000000);
    Set(5,0x30,0x9000000);Set(5,0x34,0x9000004);Set(11,0,0x5000000);
    Set(6,0,cheats::kHealthVtable);Set(6,4,0x3000000);Float(6,12,100);
    Set(7,0,cheats::kMotionStateTable);Set(7,4,0x3000000);Set(7,0x18,3);
    Set(8,0,cheats::kFallActionTable);Set(8,0x1c,0x10000);Set(8,0x20,0x8000000);Set(8,0x24,0x7000000);
    Set(9,0,cheats::kFallTrackTable);Set(10,0,cheats::kFallDriverTable);Set(10,0x9c,1);
}
#define CHECK(c) do{++checks;if(!(c))return __LINE__;}while(0)
}
extern "C" void* memcpy(void* a,const void* b,size_t n){Copy(a,b,n);return a;}
extern "C" void* memset(void* a,int v,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=uint8_t(v);return a;}
extern "C" __declspec(dllexport) int getCheckCount(){return checks;}
extern "C" __declspec(dllexport) int runTests(){
    checks=0;
    for(int action=17;action<=19;++action){
        CHECK(!cheats::ValidRequest(action,0));CHECK(!cheats::ValidRequest(action,49));
        CHECK(cheats::ValidRequest(action,50));CHECK(cheats::ValidRequest(action,100));CHECK(cheats::ValidRequest(action,500));
        CHECK(!cheats::ValidRequest(action,101));CHECK(!cheats::ValidRequest(action,525));
    }
    CHECK(!cheats::ValidRequest(20,100));
    int rates[]={50,100,500};
    for(int state=-1;state<=31;++state)for(int percent:rates){
        float expected=(state==7||state==8)?0.125f*(float(percent)*0.01f):0.125f;
        CHECK(cheats::AttackDelta(state,percent,0.125f)==expected);
        float v[]={12,-8,20};int mask=cheats::ScaleAirVelocity(state,percent,percent,v);
        if(state==15){CHECK(v[0]==12*(float(percent)*0.01f));CHECK(v[1]==-8);CHECK(v[2]==20*(float(percent)*0.01f));}
        else if(state==3){CHECK(v[0]==12);CHECK(v[1]==-8*(float(percent)*0.01f));CHECK(v[2]==20);}
        else {CHECK(v[0]==12&&v[1]==-8&&v[2]==20);CHECK(mask==0);}
    }
    CHECK(cheats::AttackDelta(7,500,0)==0);CHECK(cheats::AttackDelta(8,500,-0.1f)==-0.1f);
    CHECK(cheats::AttackDelta(8,500,2)==2);CHECK(cheats::AttackDelta(8,0,0.125f)==0.125f);
    float up[]={12,8,20};CHECK(cheats::ScaleAirVelocity(3,500,500,up)==0);CHECK(up[1]==8);
    float jump[]={12,-8,20};CHECK(cheats::ScaleAirVelocity(4,500,500,jump)==0);CHECK(jump[0]==12&&jump[1]==-8&&jump[2]==20);
    float normal[]={12,-8,20};CHECK(cheats::ScaleAirVelocity(3,500,100,normal)==0);CHECK(normal[1]==-8);
    float glide[]={12,-8,20};CHECK(cheats::ScaleAirVelocity(15,200,500,glide)==2);CHECK(glide[0]==24&&glide[1]==-8&&glide[2]==40);
    float bad[]={12,__builtin_nanf(""),20};CHECK(cheats::ScaleAirVelocity(15,200,200,bad)==0);CHECK(bad[0]==12&&bad[2]==20);
    Session();CHECK(cheats::LivingPlayer(0x4000000,Read)==0x3000000);
    CHECK(cheats::FindMotionState(0x3000000,0,Read)==0x5000000);
    CHECK(cheats::FindMotionState(0x3000000,0x5000000,Read)==0x5000000);
    CHECK(cheats::MotionState(0x3000000,0x5000000,Read)==3);Set(7,0x18,15);
    CHECK(cheats::MotionState(0x3000000,0x5000000,Read)==15);Set(7,4,0x3100000);
    CHECK(cheats::MotionState(0x3000000,0x5000000,Read)==-1);CHECK(cheats::FindMotionState(0x3000000,0,Read)==0);
    Session();Set(7,0x18,99);CHECK(cheats::MotionState(0x3000000,0x5000000,Read)==-1);
    Session();Float(6,12,0);CHECK(cheats::LivingPlayer(0x4000000,Read)==0);
    Session();Set(6,0x24,1);CHECK(cheats::LivingPlayer(0x4000000,Read)==0);
    Session();Set(4,4,2);CHECK(cheats::LivingPlayer(0x4000000,Read)==0);
    Session();Set(9,0,cheats::kPoseTable);Set(9,4,0x3000000);CHECK(cheats::PlayerPose(0x7000000,0x3000000,Read));
    Set(9,4,0x3100000);CHECK(!cheats::PlayerPose(0x7000000,0x3000000,Read));
    Session();CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0x8000000);
    Set(8,0x1c,0x20000);CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0);
    Session();Set(8,0x1c,0x1ffff);CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0);
    Session();Set(9,0,0);CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0);
    Session();Set(10,0,0);CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0);
    Session();Set(10,0x9c,0);CHECK(cheats::PlayerFallDriver(0x6000000,0x3000000,Read)==0);
    Session();CHECK(cheats::FindMotionState(0,0x5000000,Read)==0);
    return 0;
}
