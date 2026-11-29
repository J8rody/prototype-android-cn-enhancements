#pragma once
#include "cheats_core.h"

namespace cheats {
// Used only on the engine thread. Own exactly one reference; never reset the game's other references.
class GodModeState {
    uint32_t health_=0,entity_=0,handle_=0;
    bool owned_=false;
    template<class Read> bool Alive(Read read) const {
        uint32_t header[2]={};
        return health_ && Heap(health_,0x28) && read(health_,header,sizeof(header))
                && header[0]==kHealthVtable && header[1]==entity_ && Resolve(handle_,read)==entity_;
    }
    void Forget(){health_=entity_=handle_=0;owned_=false;}
    template<class Read> bool Capture(uint32_t health,Read read) {
        uint32_t header[2]={},table=0;uint16_t index=0,generation=0;
        if(!PlayerHealth(health,read) || !read(health,header,sizeof(header))
                || !read(header[1]+0x58,&index,2) || !read(kEntities,&table,4)
                || !Heap(table,8) || !read(table+uint32_t(index)*8+4,&generation,2))return false;
        uint32_t handle=uint32_t(index)|(uint32_t(generation)<<16);
        if(Resolve(handle,read)!=header[1])return false;
        health_=health;entity_=header[1];handle_=handle;return true;
    }
public:
    bool ownsReference() const{return owned_;}
    uint32_t health() const{return health_;}
    template<class Read> int Counter(Read read) const {
        int count=0;
        return Alive(read) && read(health_+0x20,&count,4) && count>=0 && count<=65536?count:-1;
    }
    template<class Read> bool Active(Read read) const{return owned_ && Counter(read)>0;}
    // Change calls the actual engine handler and verifies its exact +/-1 result.
    // Returns 1 protected, 0 off, -2 no current player, -7 invalid/unapplied state.
    template<class Read,class Change> int Update(bool wanted,uint32_t playerHealth,Read read,Change change) {
        if(health_ && !Alive(read))Forget();
        int count=Counter(read);
        if(owned_ && count==0)owned_=false; // A game reset already removed our contribution.
        if(owned_ && (!wanted || (playerHealth && playerHealth!=health_))) {
            if(count<=0 || !change(health_,false) || Counter(read)!=count-1)return -7;
            Forget();
        }
        if(!wanted){Forget();return 0;}
        if(owned_)return Active(read)?1:-7;
        if(!playerHealth)return -2;
        if(!Capture(playerHealth,read))return -7;
        count=Counter(read);
        if(count<0 || count>=65536 || !change(health_,true) || Counter(read)!=count+1){Forget();return -7;}
        owned_=true;return 1;
    }
};
}
