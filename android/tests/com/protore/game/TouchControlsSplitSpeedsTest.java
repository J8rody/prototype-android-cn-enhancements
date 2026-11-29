package com.protore.game;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;

/** Production setting gestures/readback; native callback execution is verified separately. */
public final class TouchControlsSplitSpeedsTest {
    static int checks;static int[] values;
    static void check(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
    static void state(){CheatBridge.current=new CheatBridge.State(values);}
    static void draw(AdaptiveSettingsPanel p){TouchControlsCheatRuntimeTest.draw(p);}
    static void tap(AdaptiveSettingsPanel p,int a){TouchControlsCheatRuntimeTest.tap(p,TouchControlsCheatRuntimeTest.control(p,a).rect);}
    static void ack(int action,int value){
        if(action>=17&&action<=19)values[24+action-17]=value;
        else if(action==15){for(int i=24;i<=26;i++)values[i]=100;}
        values[6]=CheatBridge.requests;values[7]=0;state();
    }
    static void trace(AdaptiveSettingsPanel p,int action,String name)throws Exception{
        AdaptiveSettingsPanel.Hit h=TouchControlsCheatRuntimeTest.control(p,400+action);
        float x=p.content.centerX(),y=p.content.centerY(),shift=p.content.bottom-8-h.rect.bottom;
        TouchControlsCheatRuntimeTest.event(p,0,x,y);TouchControlsCheatRuntimeTest.event(p,2,x,y+shift);TouchControlsCheatRuntimeTest.event(p,1,x,y+shift);draw(p);
        TouchControlsCheatRuntimeTest.trace(p,name);
    }
    public static void main(String[] args)throws Exception{
        int[] old={1,1,0,0,0,0x7ffff,0,0,2,56,100,150,100,100,100,100,0,0,0,0,0,1,0,0};
        CheatState legacy=new CheatState(old);check(legacy.available(8),"v0.57 movement implementation retained");
        for(int action=17;action<=19;action++)check(!legacy.available(action),"old native cannot claim split speeds");
        old[9]=58;check(!new CheatState(old).available(8),"v0.58 clock cannot claim movement-only semantics");
        for(int[] size:new int[][]{{1600,900},{1024,620},{915,412},{640,360}}){
            TouchControlsCheatRuntimeTest.width=size[0];TouchControlsCheatRuntimeTest.height=size[1];CheatBridge.requests=0;
            values=new int[]{1,1,0,0,0,0x7ffff,0,0,2,59,100,100,100,100,100,100,0,0,0,0,0,1,0,0,100,100,100,1,0};state();
            AdaptiveSettingsPanel p=SettingsTestDriver.panel(new TouchControls(new Context()));p.selectCategory(4);
            Canvas c=TouchControlsCheatRuntimeTest.draw(p);
            check(c.texts.contains("玩家移动速度")&&!c.texts.contains("玩家整体速度"),"movement restored and clock UI removed");
            for(String title:new String[]{"攻击速度","滑翔速度","坠落速度"})check(c.texts.contains(title),"new independent title "+title);
            check(CheatBridge.current.available(8),"movement available in new protocol");
            for(int action=17;action<=19;action++){
                check(CheatBridge.current.available(action),"verified split action available");
                tap(p,400+action);draw(p);check(p.popupHits.size()==19,"full 0.5 to 5 range");
                TouchControlsCheatRuntimeTest.tap(p,TouchControlsCheatRuntimeTest.choice(p,0));draw(p);
                check(CheatBridge.lastAction==action&&CheatBridge.lastValue==50,"independent half-speed request");
                check(CheatBridge.current.percent(action)==100,"await native readback");ack(action,50);draw(p);
                check(CheatBridge.current.percent(action)==50,"independent native rate parsed");
                for(int other=17;other<=19;other++)if(other!=action)check(CheatBridge.current.percent(other)==100,"other speed unchanged");
                tap(p,500+action);check(CheatBridge.lastAction==action&&CheatBridge.lastValue==100,"individual reset");ack(action,100);draw(p);
                tap(p,400+action);draw(p);TouchControlsCheatRuntimeTest.tap(p,TouchControlsCheatRuntimeTest.choice(p,18));
                check(CheatBridge.lastAction==action&&CheatBridge.lastValue==500,"independent max request");ack(action,500);draw(p);
                tap(p,500+action);ack(action,100);draw(p);
            }
            trace(p,17,"split-"+size[0]+"-attack");trace(p,19,"split-"+size[0]+"-air");
            values[24]=200;values[25]=300;values[26]=400;state();draw(p);tap(p,415);
            check(CheatBridge.lastAction==15,"global runtime reset");ack(15,0);draw(p);
            for(int action=17;action<=19;action++)check(CheatBridge.current.percent(action)==100,"global reset readback");
            int before=CheatBridge.requests;values[27]=-1;state();draw(p);tap(p,417);draw(p);
            check(CheatBridge.requests==before,"new layout verification failure guarded");
            check(CheatBridge.current.available(8)&&CheatBridge.current.available(16),"original movement/blue retained on new-layout failure");
            values[27]=1;values[1]=0;values[8]=1;state();draw(p);tap(p,419);draw(p);
            check(CheatBridge.requests==before,"unloaded guard");
        }
        System.out.println("PASS: "+checks+" split-speed UI/protocol assertions (3 independent rates, 4 screens, reset, legacy and failure guards)");
    }
}
