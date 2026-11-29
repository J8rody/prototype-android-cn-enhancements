#include "../cheat_runtime.h"
extern "C" {int _fltused=0;}
namespace {
struct Block {uint32_t address,size;uint8_t bytes[1024];} blocks[9];
int checks=0,writes=0,badWrites=0;
void Copy(void* out,const void* in,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(out)[i]=static_cast<const uint8_t*>(in)[i];}
void Zero(void* p,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(p)[i]=0;}
bool Equal(const void* a,const void* b,size_t n){for(size_t i=0;i<n;++i)if(static_cast<const uint8_t*>(a)[i]!=static_cast<const uint8_t*>(b)[i])return false;return true;}
void Put(int i,uint32_t p,uint32_t n){blocks[i].address=p;blocks[i].size=n;Zero(blocks[i].bytes,sizeof(blocks[i].bytes));}
void Set(int i,unsigned p,uint32_t v){Copy(blocks[i].bytes+p,&v,4);}
void Float(int i,unsigned p,float v){Copy(blocks[i].bytes+p,&v,4);}
float At(int i,unsigned p){float v=0;Copy(&v,blocks[i].bytes+p,4);return v;}
bool Read(uint32_t p,void* out,size_t n){for(auto& b:blocks)if(p>=b.address&&uint64_t(p)+n<=uint64_t(b.address)+b.size){Copy(out,b.bytes+p-b.address,n);return true;}return false;}
void WriteFloat(uint32_t p,float v){++writes;if(p!=0x40001b8)++badWrites;for(auto& b:blocks)if(p>=b.address&&p+4<=b.address+b.size)Copy(b.bytes+p-b.address,&v,4);}
void WriteByte(uint32_t p,uint8_t v){++writes;if(p!=0x500000c)++badWrites;for(auto& b:blocks)if(p>=b.address&&p<b.address+b.size)b.bytes[p-b.address]=v;}
void Session(bool query=false){
    writes=badWrites=0;Put(0,cheats::kPlayerCount,4);Set(0,0,1);Put(1,cheats::kPlayerControls,4);Set(1,0,0x1000000);
    Put(2,cheats::kEntities,4);Set(2,0,0x2000000);Put(3,0x1000000,0xe0);Set(3,0,0x10000);Set(3,16,1);
    Put(4,0x2000000,32);Set(4,0,0x3000000);Set(4,4,1);Set(4,8,0x3100000);Set(4,12,1);
    Put(5,0x3000000,0x60);Set(5,0x58,0);Put(6,0x4000000,0x240);Set(6,0,cheats::kHealthVtable);Set(6,4,0x3000000);
    Float(6,12,80);Float(6,20,100);Float(6,0x1b8,30);Put(7,0x5000000,0x20);Set(7,0,query?0x7cd9e60c:0x7cd9e600);Set(7,4,20);Set(7,8,query?34:33);
    Put(8,0x3100000,0x60);Set(8,0x58,1);
}
#define CHECK(v) do{++checks;if(!(v))return __LINE__;}while(0)
}
extern "C" void* memcpy(void* a,const void* b,size_t n){Copy(a,b,n);return a;}
extern "C" void* memset(void* a,int v,size_t n){for(size_t i=0;i<n;++i)static_cast<uint8_t*>(a)[i]=uint8_t(v);return a;}
extern "C" __declspec(dllexport) int getCheckCount(){return checks;}
extern "C" __declspec(dllexport) int runTests(){
    checks=0;CHECK(cheats::ValidRequest(16,0));CHECK(cheats::ValidRequest(16,1));CHECK(!cheats::ValidRequest(16,2));CHECK(!cheats::ValidRequest(17,0));
    Session();cheats::BlueOverride consume;uint8_t health[0x240];Copy(health,blocks[6].bytes,sizeof(health));
    CHECK(consume.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(At(6,0x1b8)==0);CHECK(At(6,12)==80);
    CHECK(consume.Finish(Read,WriteFloat,WriteByte));CHECK(Equal(health,blocks[6].bytes,sizeof(health)));CHECK(writes==2&&badWrites==0);
    Float(6,0x1b8,40);CHECK(!consume.Finish(Read,WriteFloat,WriteByte));CHECK(At(6,0x1b8)==40&&writes==2);
    Session(true);cheats::BlueOverride query;CHECK(query.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(writes==0);
    CHECK(query.Finish(Read,WriteFloat,WriteByte));CHECK(blocks[7].bytes[12]==1);CHECK(At(6,12)==80&&At(6,20)==100);CHECK(writes==1&&badWrites==0);
    Session(true);Float(6,12,0);cheats::BlueOverride dead;CHECK(!dead.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(!dead.Finish(Read,WriteFloat,WriteByte));CHECK(writes==0);
    Session(true);blocks[6].bytes[0x24]=1;cheats::BlueOverride marked;CHECK(!marked.Begin(0x4000000,0x5000000,Read,WriteFloat));
    Session(true);Set(6,4,0x3100000);cheats::BlueOverride npc;CHECK(!npc.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(writes==0);
    Session();Set(4,4,2);cheats::BlueOverride stale;CHECK(!stale.Begin(0x4000000,0x5000000,Read,WriteFloat));
    Session();Set(0,0,0);cheats::BlueOverride unloaded;CHECK(!unloaded.Begin(0x4000000,0x5000000,Read,WriteFloat));
    Session();Set(7,8,11);cheats::BlueOverride damage;CHECK(!damage.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(writes==0);
    Session();Float(6,0x1b8,-1);cheats::BlueOverride invalid;CHECK(!invalid.Begin(0x4000000,0x5000000,Read,WriteFloat));
    Session();Float(6,0x1b8,__builtin_nanf(""));cheats::BlueOverride nan;CHECK(!nan.Begin(0x4000000,0x5000000,Read,WriteFloat));
    Session();cheats::BlueOverride replaced;CHECK(replaced.Begin(0x4000000,0x5000000,Read,WriteFloat));Set(6,0,0x7c000000);
    CHECK(!replaced.Finish(Read,WriteFloat,WriteByte));CHECK(writes==1);
    Session(true);cheats::BlueOverride died;CHECK(died.Begin(0x4000000,0x5000000,Read,WriteFloat));Float(6,12,0);
    CHECK(!died.Finish(Read,WriteFloat,WriteByte));CHECK(writes==0&&blocks[7].bytes[12]==0);
    Session();Float(6,0x1b8,0);cheats::BlueOverride noCost;CHECK(noCost.Begin(0x4000000,0x5000000,Read,WriteFloat));CHECK(noCost.Finish(Read,WriteFloat,WriteByte));CHECK(At(6,0x1b8)==0&&badWrites==0);
    return 0;
}
