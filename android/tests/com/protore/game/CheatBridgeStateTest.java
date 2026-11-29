package com.protore.game;

/** Run with production classes first: validates the real JNI snapshot-to-UI state contract. */
public final class CheatBridgeStateTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        CheatBridge.State state=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0,0});
        check(state.status().equals("正在检查玩家状态"),"first probe is not misreported as no save");
        check(!state.available(2),"initial probe cannot execute");
        state=new CheatBridge.State(new int[]{1,1,0,0,0,63,0,0,-2});
        check(state.status().equals("引擎同步未就绪"),"stale state reports missing sync");
        check(!state.available(2),"stale loaded bit cannot authorize progress changes");
        state=new CheatBridge.State(new int[]{1,1,0,0,0,63,0,0,2});
        check(state.status().equals("已载入存档"),"positive direct query reports loaded");
        for(int action=1;action<=6;action++)check(state.available(action),"all probed operations are available");
        state=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0,1});
        check(state.status().equals("尚未载入存档"),"only completed empty query says no save");
        state=new CheatBridge.State(new int[]{1,0,1,0,0,0,0,0,-2});
        check(state.available(1),"disabling god remains possible while state changes");
        System.out.println("PASS: "+checks+" production cheat snapshot-state assertions");
    }
}
