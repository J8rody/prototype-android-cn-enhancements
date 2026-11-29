#pragma once
#include "cheats_core.h"
#include "cheat_layouts.h"

namespace cheats {
constexpr int kTime=7,kMove=8,kJumpHeight=9,kJumpDistance=10,kWallHeight=11,kWallDistance=12;
constexpr int kAmmo=13,kOneHit=14,kReset=15,kBlue=16,kAttackSpeed=17,kGlideSpeed=18,kFallSpeed=19;
inline bool ValidRequest(int action,int value) {
    if(action<1 || action>kFallSpeed)return false;
    if(action==1 || action==kAmmo || action==kOneHit || action==kBlue)return value==0 || value==1;
    if(action==3)return value>=1 && value<=10;
    if(action==kTime)return value>=20 && value<=300 && value%10==0;
    if((action>=kMove && action<=kWallDistance) || (action>=kAttackSpeed && action<=kFallSpeed))
        return value>=50 && value<=500 && value%25==0;
    return value==0;
}
inline bool Finite(float v,float limit=100000000.0f) {return __builtin_isfinite(v) && v>=-limit && v<=limit;}
struct RuntimeValues {
    int percent[6]={100,100,100,100,100,100};
    int ammo=0,oneHit=0,blue=0;
    float Factor(int action) const {return float(percent[action-kTime])*.01f;}
    bool MotionChanged(const MotionLayout& spec) const {
        if(spec.kind==1)return percent[kJumpHeight-kTime]!=100 || percent[kJumpDistance-kTime]!=100;
        if(spec.kind==2)return percent[kWallHeight-kTime]!=100 || percent[kWallDistance-kTime]!=100;
        if(spec.kind==3)return percent[kWallHeight-kTime]!=100;
        return percent[kMove-kTime]!=100;
    }
};
// Operates only on a private copy of this exact Track type. Zero defaults and negative sentinels stay intact.
inline bool ScaleTrack(const MotionLayout& spec,const RuntimeValues& values,bool begin,void* bytes) {
    if(spec.kind==2 && begin)return false; // Away jump velocity is scaled after the original launch calculation.
    auto* b=static_cast<uint8_t*>(bytes);bool changed=false;
    for(unsigned i=0;i<spec.count;++i) {
        const auto& field=spec.fields[i];
        float original=0;__builtin_memcpy(&original,b+field.offset,4);
        float factor=values.Factor(field.action),scaled=original;
        if(!Finite(original))return false;
        if(factor!=1.0f && original>0.0f) {scaled=original*factor;if(!Finite(scaled))return false;changed=true;}
        __builtin_memcpy(b+field.offset,&scaled,4);
    }
    return changed;
}
inline bool ScaleLaunch(uint8_t kind,const RuntimeValues& values,float velocity[3]) {
    unsigned count=kind==1?1:kind==2?3:0;
    if(!count)return false;
    for(unsigned i=0;i<count;++i) {
        if(!Finite(velocity[i]))return false;
        int action=kind==1?kJumpDistance:i==1?kWallHeight:kWallDistance;
        velocity[i]*=values.Factor(action);
        if(!Finite(velocity[i]))return false;
    }
    return true;
}
template<class Read> uint32_t CurrentPlayer(uint32_t health,Read read) {
    uint32_t owner=0;
    return PlayerHealth(health,read) && read(health+4,&owner,4)?owner:0;
}
template<class Read> bool PlayerAction(uint32_t self,const MotionLayout& spec,uint32_t health,Read read) {
    uint32_t table=0,handle=0,track=0,trackTable=0,player=CurrentPlayer(health,read);
    return player && Heap(self,0x40) && read(self,&table,4) && table==spec.actionTable
            && read(self+0x28,&handle,4) && Resolve(handle,read)==player
            && read(self+0x1c,&track,4) && Heap(track,spec.bytes) && read(track,&trackTable,4)
            && trackTable==spec.trackTable;
}
template<class Read> bool ControlledWeapon(uint32_t self,Read read) {
    uint32_t table=0,user=0,owner=0;
    if(!Heap(self,0x68) || !read(self,&table,4) || !read(self+4,&owner,4) || !Heap(owner,0x5c)
            || !read(self+0x18,&user,4))return false;
    bool known=false;for(const auto& layout:kWeaponLayouts)known|=table==layout.table;
    return known && PlayerEntity(Resolve(user,read),read);
}
// Only these two original PrototypeHealth messages are involved. The current/max health and HUD
// are never replaced: +0x1b8 is the computed Devastator cost, 20/33 consumes, 20/34 queries availability.
template<class Read> int BlueMessage(uint32_t self,uint32_t message,Read read,float& cost) {
    uint32_t header[3]={};float current=0;uint8_t dead=0;
    if(!read(message,header,sizeof(header)) || header[1]!=20)return 0;
    int kind=(header[2]&0xffff)==33 && header[0]==0x7cd9e600?1:
            (header[2]&0xffff)==34 && header[0]==0x7cd9e60c?2:0;
    if(!kind || !Heap(self,0x224) || !PlayerHealth(self,read)
            || !read(self+12,&current,4) || !Finite(current) || current<=0
            || !read(self+0x24,&dead,1) || dead
            || !read(self+0x1b8,&cost,4) || !Finite(cost) || cost<0)return 0;
    return kind;
}
struct BlueOverride {
    uint32_t self=0,message=0,owner[2]={};float cost=0;int kind=0;
    template<class Read,class FloatWrite> bool Begin(uint32_t target,uint32_t event,Read read,FloatWrite write) {
        self=target;message=event;kind=BlueMessage(self,message,read,cost);
        if(kind==1) {
            if(!read(self,owner,sizeof(owner))){kind=0;return false;}
            write(self+0x1b8,0.0f);
        }
        return kind!=0;
    }
    template<class Read,class FloatWrite,class ByteWrite> bool Finish(Read read,FloatWrite write,ByteWrite byteWrite) {
        int event=kind;kind=0;
        if(event==1) {
            uint32_t current[2]={};
            if(!read(self,current,sizeof(current)) || current[0]!=owner[0] || current[1]!=owner[1])return false;
            write(self+0x1b8,cost);return true;
        }
        float ignored=0;
        if(event==2 && BlueMessage(self,message,read,ignored)==2){byteWrite(message+12,1);return true;}
        return false;
    }
};
// 0x1111 identifies the extended proto damage message; +0x2c is the originator handle used by the
// original AdvancedHealthBehaviour to test whether damage came from the player (102b796e..102b79e3).
template<class Read> bool PlayerDamage(uint32_t self,uint32_t message,Read read,float& old,float& boosted) {
    uint32_t table=0,target=0,header[3]={},source=0;float health=0,maxHealth=0;
    if(!Heap(self,0x28) || !read(self,&table,4) || !read(self+4,&target,4) || !Heap(target,0x5c)
            || PlayerEntity(target,read) || !read(message,header,sizeof(header))
            || header[0]!=0x7cd97cd4 || header[1]!=20 || header[2]!=0x1111000b
            || !read(message+0x2c,&source,4) || !PlayerEntity(Resolve(source,read),read)
            || !read(message+12,&old,4) || !Finite(old) || old<=0
            || !read(self+12,&health,4) || !Finite(health) || health<=0
            || !read(self+20,&maxHealth,4) || !Finite(maxHealth) || maxHealth<=0)return false;
    bool known=false;for(const auto& layout:kHealthLayouts)known|=table==layout.table;
    if(!known)return false;
    // Keep the original death/armor/immunity path; only boost a real player hit. No direct health write.
    boosted=(health>maxHealth?health:maxHealth)*10000.0f;
    if(boosted<old)boosted=old;
    if(boosted>1000000000000.0f)boosted=1000000000000.0f;
    return Finite(boosted,1000000000000.0f) && boosted>old;
}
}
