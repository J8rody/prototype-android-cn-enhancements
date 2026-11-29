#include "../cheats_core.h"
namespace {
struct Block { uint32_t address, size; unsigned char bytes[256]; } blocks[9];
void Put(int i,uint32_t a,uint32_t s){blocks[i].address=a;blocks[i].size=s;for(unsigned j=0;j<256;++j)blocks[i].bytes[j]=0;}
bool Read(uint32_t p,void* out,size_t n){for(auto& b:blocks)if(p>=b.address&&uint64_t(p)+n<=uint64_t(b.address)+b.size){for(size_t j=0;j<n;++j)static_cast<unsigned char*>(out)[j]=b.bytes[p-b.address+j];return true;}return false;}
void Set(int b,int o,uint32_t v){for(int j=0;j<4;++j)blocks[b].bytes[o+j]=uint8_t(v>>(j*8));}
}
extern "C" int runTests(){
    int result=0;
    Put(0,cheats::kPlayerCount,4);Set(0,0,1);
    Put(1,cheats::kPlayerControls,4);Set(1,0,0x1000000);
    Put(2,cheats::kEntities,4);Set(2,0,0x2000000);
    Put(3,0x1000000,0xe0);Set(3,0,0x10000);Set(3,16,1);
    Put(4,0x2000000,32);Set(4,0,0x3000000);Set(4,4,1);
    Put(5,0x3000000,0x60);Set(5,0x58,0x10000);
    Set(5,0x20,0x7ce6f348);Set(5,0x24,0x3000000);Set(5,0x30,0x6000000);Set(5,0x34,0x6000004);
    Put(8,0x6000000,16);Set(8,0,0x4000000);
    Put(6,0x4000000,0x28);Set(6,0,cheats::kHealthVtable);Set(6,4,0x3000000);
    Put(7,0x5000000,0x28);Set(7,4,20);Set(7,8,11);
    if(cheats::SessionHealth(0,Read)!=0x4000000)result|=16384;
    if(cheats::SessionHealth(0x7000000,Read)!=0x4000000)result|=32768;
    Set(5,0x24,0x3000080);
    if(cheats::SessionHealth(0,Read)!=0)result|=65536;
    Set(5,0x24,0x3000000);Set(5,0x34,0x6000005);
    if(cheats::SessionHealth(0,Read)!=0)result|=131072;
    Set(5,0x34,0x6001000);
    if(cheats::SessionHealth(0,Read)!=0)result|=262144;
    Set(5,0x34,0x6000004);Set(0,0,0);
    if(cheats::SessionHealth(0,Read)!=0)result|=524288;
    Set(0,0,1);Set(4,4,2);
    if(cheats::SessionHealth(0,Read)!=0)result|=1048576;
    Set(4,4,1);
    uint32_t code[40]={};code[25]=0xd001a6a9;code[26]=0xf947d929;code[23]=0x1b087e68;code[36]=0xf9400500;
    if(cheats::HashSlotAddress(0xf3ba80,code)!=0x4411fb0)result|=2048;
    code[25]=0x9001a6c9;code[26]=0xf946f929;
    if(cheats::HashSlotAddress(0xf3cb00,code)!=0x4414df0)result|=4096;
    code[36]=0;
    if(cheats::HashSlotAddress(0xf3cb00,code)!=0)result|=8192;
    return result;
}
