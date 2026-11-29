package com.protore.game;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
public final class TouchControlsCheatsTest {
    static int checks,width,height;
    static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    static void event(AdaptiveSettingsPanel p,int a,float x,float y){p.touch(new MotionEvent(a,0,new int[]{9},new float[]{x},new float[]{y}));}
    static void tap(AdaptiveSettingsPanel p,RectF r){event(p,0,r.centerX(),r.centerY());event(p,1,r.centerX(),r.centerY());}
    static Canvas draw(AdaptiveSettingsPanel p){Canvas c=new Canvas();p.draw(c,width,height,1,new float[4]);return c;}
    static AdaptiveSettingsPanel.Hit hit(AdaptiveSettingsPanel p,int a){
        for(int n=0;n<20;n++){
            AdaptiveSettingsPanel.Hit t=null;for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.action==a)t=h;
            if(t==null)throw new AssertionError("Missing "+a);
            if(t.rect.top>=p.content.top&&t.rect.bottom<=p.content.bottom)return t;
            float x=p.content.centerX(),y=p.content.centerY(),d=p.content.height()*.55f*(t.rect.top<p.content.top?1:-1);
            event(p,0,x,y);event(p,2,x,y+d);event(p,1,x,y+d);draw(p);
        }throw new AssertionError("Cannot reach "+a);
    }
    public static void main(String[] args)throws Exception{
        for(int[] s:new int[][]{{1600,900},{1024,620},{915,412},{640,360}}){
            width=s[0];height=s[1];CheatBridge.requests=0;CheatBridge.current=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0});
            TouchControls view=new TouchControls(new Context());AdaptiveSettingsPanel p=SettingsTestDriver.panel(view);
            draw(p);tap(p,p.tabs[4]);Canvas c=draw(p);
            check(p.category()==4,"cheat tab reachable on "+width);check(c.texts.contains("尚未载入存档"),"unloaded badge");
            CheatBridge.current=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0,0});c=draw(p);
            check(c.texts.contains("正在检查玩家状态"),"pending scan is not a no-save message");
            CheatBridge.current=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0,-2});c=draw(p);
            check(c.texts.contains("引擎同步未就绪"),"missing heartbeat is not a no-save message");
            CheatBridge.current=new CheatBridge.State(new int[]{1,0,0,0,0,0,0,0});draw(p);
            tap(p,hit(p,201).rect);draw(p);check(CheatBridge.requests==0,"unloaded request rejected");
            CheatBridge.current=new CheatBridge.State(new int[]{1,1,0,0,0,63,0,0});c=draw(p);check(c.texts.contains("已载入存档"),"live badge");
            tap(p,hit(p,201).rect);draw(p);check(CheatBridge.requests==1&&CheatBridge.lastAction==1&&CheatBridge.lastValue==1,"god queued");
            CheatBridge.current=new CheatBridge.State(new int[]{1,1,1,1,2,63,1,0});draw(p);tap(p,hit(p,201).rect);check(CheatBridge.lastValue==0,"god off");
            CheatBridge.current=new CheatBridge.State(new int[]{1,1,0,0,2,63,2,0});draw(p);
            for(int a:new int[]{202,204,205,206}){
                int before=CheatBridge.requests;tap(p,hit(p,a).rect);draw(p);check(CheatBridge.requests==before,"confirmation first");
                tap(p,p.popupHits.get(0).rect);draw(p);check(CheatBridge.requests==before,"cancel no mutation");
            }
            tap(p,hit(p,210).rect);draw(p);check(p.popupHits.size()==10,"ten stages");tap(p,p.popupHits.get(1).rect);draw(p);
            tap(p,hit(p,203).rect);draw(p);tap(p,p.popupHits.get(1).rect);draw(p);
            check(CheatBridge.lastAction==3&&CheatBridge.lastValue==2,"selected stage dispatched");
            int before=CheatBridge.requests;tap(p,hit(p,202).rect);draw(p);check(CheatBridge.requests==before,"busy no duplicate");
            CheatBridge.current=new CheatBridge.State(new int[]{1,1,0,0,2,63,CheatBridge.requests,-4});c=draw(p);
            check(c.texts.stream().anyMatch(t->t.contains("操作未完成")),"native error shown");
        }
        System.out.println("PASS: "+checks+" cheat-page assertions (phone/tablet entry, requests, confirmations, stages, errors)");
    }
}
