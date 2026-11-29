package com.protore.game;

/** Native cheat protocol and immutable readback, shared by the UI and host-side integration checks. */
class CheatState {
    static final int TIME=7,MOVE=8,JUMP_HEIGHT=9,JUMP_DISTANCE=10,WALL_HEIGHT=11,WALL_DISTANCE=12,
            AMMO=13,ONE_HIT=14,RESET=15,BLUE=16,ATTACK_SPEED=17,GLIDE_SPEED=18,FALL_SPEED=19;
    final int binding,loaded,requested,active,blocked,capabilities,serial,result,gate;
    final boolean extended;
    final int ammo,oneHit,motionObserved,ammoObserved,damageObserved,extensionReady;
    final int blue,blueObserved;
    private final boolean blueProtocol;
    private final boolean splitProtocol,movementProtocol;
    final int splitObserved;
    private final int[] splitPercent={100,100,100};
    private final int[] percent={100,100,100,100,100,100};
    CheatState(int[] values) {
        binding=values[0];loaded=values[1];requested=values[2];active=values[3];blocked=values[4];
        capabilities=values[5];serial=values[6];result=values[7];gate=values.length>8?values[8]:(loaded==1?2:1);
        extended=values.length>=22 && (values[9]==56||values[9]==58||values[9]==59);
        movementProtocol=extended&&values[9]!=58;
        splitProtocol=extended&&values[9]==59&&values.length>=29&&values[27]==1;
        if(splitProtocol)for(int i=0;i<3;i++)if(valid(ATTACK_SPEED+i,values[24+i]))splitPercent[i]=values[24+i];
        splitObserved=splitProtocol?values[28]:0;
        if(extended)for(int i=0;i<6;i++)if(valid(TIME+i,values[10+i]))percent[i]=values[10+i];
        ammo=extended&&values[16]==1?1:0;oneHit=extended&&values[17]==1?1:0;
        motionObserved=extended?values[18]:0;ammoObserved=extended?values[19]:0;
        damageObserved=extended?values[20]:0;extensionReady=extended?values[21]:0;
        blueProtocol=extended&&values.length>=24;
        blue=blueProtocol&&values[22]==1?1:0;blueObserved=blueProtocol?values[23]:0;
    }
    static boolean valid(int action,int value) {
        if(action<1 || action>FALL_SPEED)return false;
        if(action==1 || action==AMMO || action==ONE_HIT || action==BLUE)return value==0||value==1;
        if(action==3)return value>=1&&value<=10;
        if(action==TIME)return value>=20&&value<=300&&value%10==0;
        if((action>=MOVE&&action<=WALL_DISTANCE)||(action>=ATTACK_SPEED&&action<=FALL_SPEED))
            return value>=50&&value<=500&&value%25==0;
        return value==0;
    }
    boolean available(int action) {
        if(binding!=1 || action<1 || action>FALL_SPEED || (action>=TIME&&!extended) || (action==BLUE&&!blueProtocol)
                || (action==MOVE&&!movementProtocol) || (action>=ATTACK_SPEED&&!splitProtocol))return false;
        if(action==1&&requested==1)return true;
        if(action==RESET)return gate==1||gate==2;
        return gate==2&&loaded==1&&(action==1||(capabilities&(1<<(action-1)))!=0);
    }
    static boolean isRate(int action){return action>=TIME&&action<=WALL_DISTANCE||action>=ATTACK_SPEED&&action<=FALL_SPEED;}
    int percent(int action) {
        if(action>=ATTACK_SPEED&&action<=FALL_SPEED)return splitPercent[action-ATTACK_SPEED];
        return action>=TIME&&action<=WALL_DISTANCE?percent[action-TIME]:100;
    }
    boolean enabled(int action) {return action==1?requested==1:action==AMMO?ammo==1:action==ONE_HIT?oneHit==1:action==BLUE&&blue==1;}
    String status() {
        if(binding<0)return "当前引擎不支持";
        if(binding==0)return "等待游戏启动";
        if(gate==-2)return "引擎同步未就绪";
        if(gate==0)return "正在检查玩家状态";
        return loaded==1?"已载入存档":"尚未载入存档";
    }
}
