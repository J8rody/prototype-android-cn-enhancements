// Scoped to native animation updates and freshly emitted FallAction output. No entity clock writes.
std::atomic<int> splitPercent[3]{{100},{100},{100}},splitReady{0};
std::atomic<uint32_t> splitMotionState{0},splitObserved{0},splitPlayer{0};
bool SplitWanted(){for(auto& value:splitPercent)if(value.load()!=100)return true;return false;}
void MaintainSplitState(uint32_t health) {
    uint32_t player=cheats::LivingPlayer(health,Read);
    splitPlayer.store(player);
    splitMotionState.store(cheats::FindMotionState(player,splitMotionState.load(),Read));
}
void ObserveSplit(int mask) {
    if(!(splitObserved.fetch_or(uint32_t(mask))&uint32_t(mask)))__android_log_print(ANDROID_LOG_INFO,"protore",
            "cheats: split speed callback observed mask=%d (attack=1 glide=2 fall=4)",mask);
}
void SplitSpeedCall(Ctx* ctx,const ExtensionHook& hook) {
    if(splitReady.load()!=1 || !SplitWanted()){hook.original(ctx);return;}
    const uint32_t self=ctx->ecx,stack=ctx->esp;
    uint32_t cached=splitPlayer.load();
    if(!cached){hook.original(ctx);return;}
    if(hook.va==cheats::kPoseUpdate) {
        if(splitPercent[0].load()==100 || !cheats::PlayerPose(self,cached,Read)){hook.original(ctx);return;}
    } else {
        uint16_t index=0xffff;
        if((splitPercent[1].load()==100 && splitPercent[2].load()==100)
                || !Read(self+0x1c,&index,2) || index!=playerIndex.load()){hook.original(ctx);return;}
    }
    uint32_t player=cheats::LivingPlayer(seenHealth.load(),Read);
    if(player!=cached){hook.original(ctx);return;}
    int state=cheats::MotionState(player,splitMotionState.load(),Read);
    if(hook.va==cheats::kPoseUpdate) {
        float original=0,scaled=0;
        bool apply=cheats::PlayerPose(self,player,Read) && Read(stack+4,&original,4);
        if(apply){scaled=cheats::AttackDelta(state,splitPercent[0].load(),original);apply=scaled!=original;}
        if(apply)WriteFloat(stack+4,scaled);
        hook.original(ctx);
        if(apply){WriteFloat(stack+4,original);ObserveSplit(1);}
        return;
    }
    uint32_t phase=1;float delta=0;
    bool valid=Read(stack+4,&phase,4) && phase==0 && Read(stack+8,&delta,4) && cheats::Finite(delta,1.0f) && delta>0;
    hook.original(ctx);
    if(!valid || !(ctx->eax&0xff))return;
    // Recheck after the original callback: handles, Track, driver type and player state may have changed.
    player=cheats::LivingPlayer(seenHealth.load(),Read);
    state=cheats::MotionState(player,splitMotionState.load(),Read);
    uint32_t driver=cheats::PlayerFallDriver(self,player,Read);float velocity[3]={};
    if(!driver || !Read(driver+0x84,velocity,sizeof(velocity)))return;
    int mask=cheats::ScaleAirVelocity(state,splitPercent[1].load(),splitPercent[2].load(),velocity);
    if(mask==2){WriteFloat(driver+0x84,velocity[0]);WriteFloat(driver+0x8c,velocity[2]);}
    else if(mask==4)WriteFloat(driver+0x88,velocity[1]);
    if(mask)ObserveSplit(mask);
}
