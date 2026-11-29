package com.protore.game;
final class CheatBridge {
    static final class State extends CheatState {
        State(int[] v){super(v);}
    }
    static State current=new State(new int[]{1,0,0,0,0,0,0,0});
    static int requests,lastAction,lastValue;
    static int initializeCalls;
    static State state(){return current;}
    static void initialize(){initializeCalls++;}
    static int request(int a,int v){if(!CheatState.valid(a,v))return -5;lastAction=a;lastValue=v;return ++requests;}
    static String error(int c){return "操作未完成（"+c+"）";}
}
