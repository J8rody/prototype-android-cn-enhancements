package com.protore.game;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;

/** Production gestures to the JNI recording bridge and production readback; no live game simulation. */
public final class TouchControlsCheatRuntimeTest {
    static int checks,width,height;static int[] state;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static void event(AdaptiveSettingsPanel p,int a,float x,float y){p.touch(new MotionEvent(a,0,new int[]{9},new float[]{x},new float[]{y}));}
    static void tap(AdaptiveSettingsPanel p,RectF r){event(p,0,r.centerX(),r.centerY());event(p,1,r.centerX(),r.centerY());}
    static Canvas draw(AdaptiveSettingsPanel p){Canvas c=new Canvas();p.draw(c,width,height,1,new float[4]);return c;}
    static void readback(){CheatBridge.current=new CheatBridge.State(state);}
    static void acknowledge(int action,int value){
        if(action>=7&&action<=12)state[action+3]=value;
        else if(action==13)state[16]=value;else if(action==14)state[17]=value;
        else if(action==15){for(int i=10;i<=15;i++)state[i]=100;state[16]=state[17]=0;}
        state[6]=CheatBridge.requests;state[7]=0;readback();
    }
    static AdaptiveSettingsPanel.Hit control(AdaptiveSettingsPanel p,int a){
        for(int n=0;n<30;n++){
            AdaptiveSettingsPanel.Hit t=null;for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.action==a)t=h;
            if(t==null)throw new AssertionError("Missing "+a);
            if(a==415||t.rect.top>=p.content.top&&t.rect.bottom<=p.content.bottom)return t;
            float x=p.content.centerX(),y=p.content.centerY(),d=p.content.height()*.7f*(t.rect.top<p.content.top?1:-1);
            event(p,0,x,y);event(p,2,x,y+d);event(p,1,x,y+d);draw(p);
        }throw new AssertionError("Cannot reach "+a+" at "+width);
    }
    static RectF choice(AdaptiveSettingsPanel p,int index){
        for(int n=0;n<30;n++){
            AdaptiveSettingsPanel.Hit t=p.popupHits.get(index);
            if(t.rect.top>=p.popupBody.top&&t.rect.bottom<=p.popupBody.bottom)return t.rect;
            float x=p.popupBody.centerX(),y=p.popupBody.centerY(),d=p.popupBody.height()*.7f*(t.rect.top<p.popupBody.top?1:-1);
            event(p,0,x,y);event(p,2,x,y+d);event(p,1,x,y+d);draw(p);
        }throw new AssertionError("Cannot reach choice "+index);
    }
    static void trace(AdaptiveSettingsPanel p,String name)throws Exception{
        Class<?> type=Class.forName("com.protore.game.TouchControlsPanelSnapshotTest$TraceCanvas");
        Constructor<?> ctor=type.getDeclaredConstructor();ctor.setAccessible(true);Canvas c=(Canvas)ctor.newInstance();
        p.draw(c,width,height,1,new float[4]);Method result=type.getDeclaredMethod("result",int.class,int.class);result.setAccessible(true);
        Path out=Path.of(System.getProperty("protore.settingsSnapshots"));Files.createDirectories(out);
        Files.writeString(out.resolve(name+".svg"),(String)result.invoke(c,width,height));
    }
    public static void main(String[] args)throws Exception{
        for(int a=7;a<=12;a++){
            check(CheatState.valid(a,100),"default");check(!CheatState.valid(a,101),"off-step");
            check(!CheatState.valid(a,0),"zero");check(!CheatState.valid(a,501),"oversize");
        }
        CheatState legacy=new CheatState(new int[]{1,1,0,0,0,32767,0,0,2});
        check(legacy.available(2),"old EP");check(!legacy.available(7),"old ABI rejects new commands");
        check(legacy.percent(7)==100&&!legacy.enabled(13),"old ABI defaults");
        for(int[] s:new int[][]{{1600,900},{1024,620},{915,412},{640,360}}){
            width=s[0];height=s[1];CheatBridge.requests=0;
            state=new int[]{1,1,0,0,0,32767,0,0,2,56,100,100,100,100,100,100,0,0,0,0,0,1};readback();
            AdaptiveSettingsPanel p=SettingsTestDriver.panel(new TouchControls(new Context()));p.selectCategory(4);Canvas c=draw(p);
            check(c.texts.contains("已载入存档"),"save badge");
            check(c.texts.contains("战斗与时间")&&c.texts.contains("移动与跳跃")&&c.texts.contains("解锁与进度"),"groups");
            trace(p,"cheats-"+width+"-top");
            for(int a:new int[]{13,14}){
                tap(p,control(p,400+a).rect);draw(p);check(CheatBridge.lastAction==a&&CheatBridge.lastValue==1,"battle enable queued");
                check(!CheatBridge.current.enabled(a),"no fake enabled state");acknowledge(a,1);draw(p);
                check(CheatBridge.current.enabled(a),"native enable readback");tap(p,control(p,400+a).rect);
                check(CheatBridge.lastValue==0,"battle disable");acknowledge(a,0);draw(p);
            }
            for(int a=7;a<=12;a++){
                tap(p,control(p,400+a).rect);draw(p);int count=p.popupHits.size();check(count==(a==7?29:19),"full range");
                int before=CheatBridge.requests;p.back();draw(p);check(before==CheatBridge.requests,"cancel no write");
                tap(p,control(p,400+a).rect);draw(p);tap(p,choice(p,count-1));draw(p);int max=a==7?300:500;
                check(CheatBridge.lastAction==a&&CheatBridge.lastValue==max,"maximum queued");
                check(CheatBridge.current.percent(a)==100,"no fake rate state");acknowledge(a,max);draw(p);
                check(CheatBridge.current.percent(a)==max,"native rate readback");tap(p,control(p,500+a).rect);
                check(CheatBridge.lastAction==a&&CheatBridge.lastValue==100,"individual reset");acknowledge(a,100);draw(p);
            }
            trace(p,"cheats-"+width+"-scrolled");
            state[10]=20;state[11]=500;state[16]=state[17]=1;state[1]=0;state[8]=1;readback();draw(p);
            check(CheatBridge.current.available(15),"reset without player");tap(p,control(p,415).rect);
            check(CheatBridge.lastAction==15&&CheatBridge.lastValue==0,"toolbar reset hit");acknowledge(15,0);draw(p);
            check(CheatBridge.current.percent(7)==100&&!CheatBridge.current.enabled(13),"reset readback");
            int before=CheatBridge.requests;tap(p,control(p,408).rect);draw(p);check(CheatBridge.requests==before,"unloaded guard");
            state[1]=1;state[8]=2;state[5]=127;state[21]=-1;readback();draw(p);
            tap(p,control(p,408).rect);draw(p);check(CheatBridge.requests==before,"unsupported guard");
        }
        System.out.println("PASS: "+checks+" runtime-cheat integration assertions (readback, ranges, switches, reset, cancel, guards; 8 production SVG traces)");
    }
}
