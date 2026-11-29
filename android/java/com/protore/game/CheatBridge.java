package com.protore.game;

/** Session-only cheats; never persist invulnerability or execute game code on Android's UI thread. */
final class CheatBridge {
    static final int GOD = 1, EP = 2, POWERS = 3, WEB = 4, EVENTS = 5, MISSION = 6;
    static final class State extends CheatState {
        State(int[] values) { super(values); }
    }
    private static boolean linked;
    private static long lastRead;
    private static State cached = new State(new int[8]);
    static {
        try { System.loadLibrary("cheats"); linked=true; }
        catch (UnsatisfiedLinkError error) { cached=new State(new int[]{-1,0,0,0,0,0,0,0}); }
    }
    static State state() {
        long now=android.os.SystemClock.uptimeMillis();
        if (linked && (lastRead==0 || now-lastRead>=200)) {
            int[] value=nativeSnapshot();
            if (value!=null && value.length>=8) cached=new State(value);
            lastRead=now;
        }
        return cached;
    }
    static void initialize() { if(linked) nativeInitialize(); }
    static int request(int action, int value) {
        if(!CheatState.valid(action,value))return -5;
        if (!linked) return -1;
        lastRead=0; return nativeRequest(action,value);
    }
    static String error(int code) {
        switch(code) {
            case -1: return "当前引擎不支持此功能";
            case -2: return "请先载入存档，等待进入游戏后再试";
            case -3: return "当前游戏未提供这个作弊接口";
            case -4: return "游戏未能执行操作，请查看运行日志";
            case -5: return "操作参数无效";
            case -6: return "上一个操作尚未完成";
            case -7: return "未能确认角色保护状态，请稍后重试";
            default: return "操作未完成（"+code+"）";
        }
    }
    private static native int[] nativeSnapshot();
    private static native void nativeInitialize();
    private static native int nativeRequest(int action,int value);
}
