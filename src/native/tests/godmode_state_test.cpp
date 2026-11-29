#include "../godmode_state.h"
namespace {
struct Block{uint32_t address,size;unsigned char bytes[256];} blocks[10];
int changes=0;bool allow=true;
void Put(int i,uint32_t a,uint32_t s){blocks[i].address=a;blocks[i].size=s;for(unsigned j=0;j<256;++j)blocks[i].bytes[j]=0;}
bool Read(uint32_t p,void* out,size_t n){for(auto& b:blocks)if(p>=b.address&&uint64_t(p)+n<=uint64_t(b.address)+b.size){for(size_t j=0;j<n;++j)static_cast<unsigned char*>(out)[j]=b.bytes[p-b.address+j];return true;}return false;}
void Set(int b,int o,uint32_t v){for(int j=0;j<4;++j)blocks[b].bytes[o+j]=uint8_t(v>>(j*8));}
int Count(int b=6){int v=0;Read(blocks[b].address+0x20,&v,4);return v;}
bool Change(uint32_t health,bool enable){++changes;if(!allow)return false;for(int b=6;b<=9;++b)if(blocks[b].address==health){Set(b,0x20,uint32_t(Count(b)+(enable?1:-1)));return true;}return false;}
void Reset(int refs=0){
    changes=0;allow=true;
    Put(0,cheats::kPlayerCount,4);Set(0,0,1);
    Put(1,cheats::kPlayerControls,4);Set(1,0,0x1000000);
    Put(2,cheats::kEntities,4);Set(2,0,0x2000000);
    Put(3,0x1000000,0xe0);Set(3,0,0x10000);Set(3,16,1);
    Put(4,0x2000000,32);Set(4,0,0x3000000);Set(4,4,1);
    Put(5,0x3000000,0x60);Set(5,0x58,0);
    Put(6,0x4000000,0x28);Set(6,0,cheats::kHealthVtable);Set(6,4,0x3000000);Set(6,0x20,uint32_t(refs));
    Put(9,0x8000000,0x28);Set(9,0,cheats::kHealthVtable);Set(9,4,0x3000000);
}
}
extern "C" int runTests(){
    int bad=0;const uint32_t health=0x4000000;
    Reset();cheats::GodModeState state;
    if(state.Update(true,health,Read,Change)!=1 || Count()!=1 || changes!=1 || !state.Active(Read))bad|=1;
    for(int i=0;i<60;++i)state.Update(true,health,Read,Change);
    if(Count()!=1 || changes!=1)bad|=2;
    if(state.Update(false,health,Read,Change)!=0 || Count()!=0 || changes!=2 || state.Active(Read))bad|=4;
    Reset(2);state={};state.Update(true,health,Read,Change);
    if(Count()!=3 || state.Update(false,health,Read,Change)!=0 || Count()!=2)bad|=8;
    Reset();state={};state.Update(true,health,Read,Change);Set(3,16,0);
    if(state.Update(true,0,Read,Change)!=1 || changes!=1)bad|=16;
    Set(3,16,1);state.Update(true,health,Read,Change);
    if(changes!=1 || Count()!=1)bad|=32;
    Set(3,16,0);
    if(state.Update(false,0,Read,Change)!=0 || Count()!=0)bad|=64;
    Reset();state={};state.Update(true,health,Read,Change);Set(4,4,2);
    if(state.Update(false,0,Read,Change)!=0 || Count()!=1 || changes!=1 || state.Active(Read))bad|=128;
    Reset();state={};state.Update(true,health,Read,Change);Set(6,0x20,0);
    if(state.Update(true,health,Read,Change)!=1 || Count()!=1 || changes!=2)bad|=256;
    Reset();state={};allow=false;
    if(state.Update(true,health,Read,Change)!=-7 || state.Active(Read) || Count()!=0)bad|=512;
    Reset(-1);state={};
    if(state.Update(true,health,Read,Change)!=-7 || changes!=0)bad|=1024;
    Reset();state={};state.Update(true,health,Read,Change);
    if(state.Update(true,0x8000000,Read,Change)!=1 || Count()!=0 || Count(9)!=1 || changes!=3)bad|=2048;
    Reset();state={};state.Update(true,health,Read,Change);allow=false;
    if(state.Update(false,health,Read,Change)!=-7 || !state.Active(Read))bad|=4096;
    allow=true;if(state.Update(false,health,Read,Change)!=0 || Count()!=0)bad|=8192;
    Reset();state={};state.Update(true,health,Read,Change);Set(6,0x20,0);
    if(state.Update(false,health,Read,Change)!=0 || Count()!=0 || changes!=1)bad|=16384;
    Reset(2);state={};state.Update(true,health,Read,Change);Set(6,0x20,4);
    state.Update(true,health,Read,Change);state.Update(false,health,Read,Change);
    if(Count()!=3 || changes!=2)bad|=32768;
    Reset(2);state={};state.Update(true,health,Read,Change);Set(6,0x20,2);state.Update(false,health,Read,Change);
    if(Count()!=1)bad|=65536;
    Reset(65536);state={};
    if(state.Update(true,health,Read,Change)!=-7 || changes!=0)bad|=131072;
    return bad;
}
