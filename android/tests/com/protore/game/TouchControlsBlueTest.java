package com.protore.game;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;

/** Real production page routing/readback with the JNI recording bridge. */
public final class TouchControlsBlueTest {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static void draw(AdaptiveSettingsPanel p){TouchControlsCheatRuntimeTest.draw(p);}
    static void tap(AdaptiveSettingsPanel p,int action){TouchControlsCheatRuntimeTest.tap(p,TouchControlsCheatRuntimeTest.control(p,action).rect);}
    static void state(int[] values){CheatBridge.current=new CheatBridge.State(values);}
    public static void main(String[] args)throws Exception{
        check(CheatState.valid(16,0)&&CheatState.valid(16,1),"blue boolean protocol");check(!CheatState.valid(16,2),"invalid blue value");
        int[] old={1,1,0,0,0,65535,0,0,2,56,100,100,100,100,100,100,0,0,0,0,0,1};
        CheatState oldState=new CheatState(old);check(!oldState.available(16)&&oldState.blue==0,"v0.56 snapshot cannot claim blue support");
        for(int[] size:new int[][]{{1600,900},{1024,620},{915,412},{640,360}}){
            TouchControlsCheatRuntimeTest.width=size[0];TouchControlsCheatRuntimeTest.height=size[1];CheatBridge.requests=0;
            int[] values={1,1,0,0,0,65535,0,0,2,56,100,150,100,100,100,100,0,0,0,0,0,1,0,0};state(values);
            AdaptiveSettingsPanel p=SettingsTestDriver.panel(new TouchControls(new Context()));p.selectCategory(4);
            Canvas canvas=TouchControlsCheatRuntimeTest.draw(p);
            check(canvas.texts.contains("无限蓝（毁灭能量）"),"blue card drawn");
            check(CheatBridge.current.available(16),"current native blue capability");
            tap(p,416);draw(p);check(CheatBridge.lastAction==16&&CheatBridge.lastValue==1,"blue enable requested");
            check(CheatBridge.current.blue==0,"does not fake enabled readback");
            values[22]=1;values[23]=5;values[6]=CheatBridge.requests;state(values);draw(p);
            check(CheatBridge.current.enabled(16)&&CheatBridge.current.blueObserved==5,"native readback parsed");
            check(CheatBridge.current.percent(8)==150,"old rate indices unchanged");
            TouchControlsCheatRuntimeTest.trace(p,"blue-"+size[0]);
            tap(p,416);check(CheatBridge.lastValue==0,"blue disable requested");values[22]=0;values[6]=CheatBridge.requests;state(values);draw(p);
            values[22]=1;state(values);draw(p);tap(p,415);check(CheatBridge.lastAction==15,"included in runtime reset");
            values[22]=0;values[6]=CheatBridge.requests;values[11]=100;state(values);draw(p);check(!CheatBridge.current.enabled(16),"reset native readback");
            int before=CheatBridge.requests;values[5]=32767;state(values);draw(p);tap(p,416);draw(p);
            check(CheatBridge.requests==before,"unsupported blue guarded");
        }
        System.out.println("PASS: "+checks+" unlimited-blue UI/protocol assertions (4 screen sizes, native readback, reset and unsupported guard)");
    }
}
