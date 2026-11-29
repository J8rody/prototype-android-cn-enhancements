#pragma once
#include "cheat_runtime.h"
namespace cheats {
constexpr uint32_t kMotionStateTable=0x7cd969b0,kPoseTable=0x7ce8875c;
constexpr uint32_t kFallActionTable=0x7cd9f628,kFallTrackTable=0x7cdb1e94,kFallDriverTable=0x7ce8c1d4;
constexpr uint32_t kPoseUpdate=0x7c920b50,kFallUpdate=0x7c033a0f;
template<class Read> bool MotionOwner(uint32_t component,uint32_t entity,Read read) {
    uint32_t header[2]={};
    return Heap(component,0x20) && read(component,header,sizeof(header))
            && header[0]==kMotionStateTable && header[1]==entity;
}
template<class Read> uint32_t FindMotionState(uint32_t entity,uint32_t cached,Read read) {
    if(!entity)return 0;
    if(MotionOwner(cached,entity,read))return cached;
    uint32_t controller[6]={};
    if(!read(entity+0x20,controller,sizeof(controller)) || controller[0]!=kControllerVtable || controller[1]!=entity)return 0;
    uint32_t begin=controller[4],end=controller[5];
    if(end<=begin || ((end-begin)&3) || end-begin>512*4 || !Heap(begin,end-begin))return 0;
    for(uint32_t p=begin;p<end;p+=4){uint32_t item=0;if(read(p,&item,4)&&MotionOwner(item,entity,read))return item;}
    return 0;
}
template<class Read> int MotionState(uint32_t entity,uint32_t cached,Read read) {
    int state=-1;
    return MotionOwner(cached,entity,read) && read(cached+0x18,&state,4) && state>=0 && state<=31?state:-1;
}
template<class Read> uint32_t LivingPlayer(uint32_t health,Read read) {
    uint32_t player=CurrentPlayer(health,read);float current=0;uint8_t dead=0;
    return player && read(health+12,&current,4) && Finite(current) && current>0
            && read(health+0x24,&dead,1) && !dead?player:0;
}
template<class Read> bool PlayerPose(uint32_t self,uint32_t player,Read read) {
    uint32_t header[2]={};
    return player && Heap(self,0x1c) && read(self,header,sizeof(header)) && header[0]==kPoseTable && header[1]==player;
}
template<class Read> uint32_t PlayerFallDriver(uint32_t self,uint32_t player,Read read) {
    uint32_t table=0,handle=0,track=0,trackTable=0,driver=0,driverTable=0;uint8_t valid=0;
    return player && Heap(self,0x44) && read(self,&table,4) && table==kFallActionTable
            && read(self+0x1c,&handle,4) && Resolve(handle,read)==player
            && read(self+0x24,&track,4) && Heap(track,0x64) && read(track,&trackTable,4) && trackTable==kFallTrackTable
            && read(self+0x20,&driver,4) && Heap(driver,0xa0) && read(driver,&driverTable,4) && driverTable==kFallDriverTable
            && read(driver+0x9c,&valid,1) && valid==1?driver:0;
}
inline float AttackDelta(int state,int percent,float delta) {
    if((state!=7 && state!=8) || percent==100 || !ValidRequest(kAttackSpeed,percent)
            || !Finite(delta,1.0f) || delta<=0)return delta;
    return delta*(float(percent)*0.01f);
}
// The original FallAction has just produced this local root velocity. Its internal velocity and
// gravity stay unchanged, so the next callback starts from an unscaled value. Y is separate from X/Z.
inline int ScaleAirVelocity(int state,int glide,int fall,float velocity[3]) {
    for(int i=0;i<3;i++)if(!Finite(velocity[i],100000.0f))return 0;
    if(state==15 && glide!=100 && ValidRequest(kGlideSpeed,glide)) {
        float factor=float(glide)*0.01f;velocity[0]*=factor;velocity[2]*=factor;return 2;
    }
    if(state==3 && velocity[1]<0 && fall!=100 && ValidRequest(kFallSpeed,fall)) {
        velocity[1]*=float(fall)*0.01f;return 4;
    }
    return 0;
}
}
