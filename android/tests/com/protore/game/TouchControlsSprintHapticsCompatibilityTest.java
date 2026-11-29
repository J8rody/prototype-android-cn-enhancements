package com.protore.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.SystemClock;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.view.MotionEvent;
import android.widget.Toast;
import java.lang.reflect.Field;

/** Reproduce the legacy-setting gate and drive actual strength selections, including reselect. */
public final class TouchControlsSprintHapticsCompatibilityTest {
    private static int checks;
    private static final String ENABLED="ui_edge_sprint_haptic",STRENGTH="ui_edge_sprint_haptic_strength";
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Object get(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    private static final class Device extends Context {
        final Vibrator legacy=new Vibrator(),modern=new Vibrator();
        final VibratorManager manager=new VibratorManager(modern);
        boolean managerPresent,legacyMissing;
        public Object getSystemService(String name){
            if(Context.VIBRATOR_MANAGER_SERVICE.equals(name))return managerPresent?manager:null;
            if(Context.VIBRATOR_SERVICE.equals(name))return legacyMissing?null:legacy;
            return super.getSystemService(name);
        }
    }
    private static final class Fixture {
        final Device device;final TouchControls view;final float x,y,r;
        Fixture(Device d,int api,boolean enabled)throws Exception{
            device=d;Build.VERSION.SDK_INT=api;SystemClock.now=1000;Toast.messages.clear();
            d.getSharedPreferences("controls",0).edit().putInt("ui_stick_run",1).putInt("ui_stick_mode",1)
                .putInt(ENABLED,enabled?1:0).putInt("ui_vibrate",1).apply();
            view=new TouchControls(d);set(view,"gameMode",true);
            x=(Float)get(view,"stickHomeX");y=(Float)get(view,"stickHomeY");r=(Float)get(view,"stickR");
        }
        void event(int action,float distance){view.onTouchEvent(new MotionEvent(action,0,new int[]{4},new float[]{x+r*distance},new float[]{y}));}
        void entry(){setPanel(false);event(0,0);event(2,1);}
        void setPanel(boolean value){try{set(view,"panelOpen",value);}catch(Exception e){throw new AssertionError(e);}}
        void preview(int level)throws Exception{
            SettingsTestDriver.category(view,2);SettingsTestDriver.choose(view,STRENGTH,level);
        }
    }
    private static void legacyGate()throws Exception{
        Device d=new Device();d.getContentResolver().hapticFeedbackEnabled=0;
        Fixture f=new Fixture(d,35,true);f.entry();
        check(d.legacy.effects.size()==1,"device supports vibration but obsolete touch setting must not silently block game haptics");
        check((Boolean)get(f.view,"stickRun"),"same crossing still sends sprint input");
        d.getContentResolver().denySettings=true;f.event(2,.5f);SystemClock.now+=300;f.event(2,1);
        check(d.legacy.effects.size()==2,"unrelated legacy settings access must not be needed");
    }
    private static void previews()throws Exception{
        Device d=new Device();Fixture f=new Fixture(d,35,false);
        f.preview(2);check(d.legacy.effects.size()==1,"strength selection immediately previews even when edge toggle is off");
        check(f.view.hapticFeedbackCalls==0,"strength preview replaces generic buzz instead of producing two pulses");
        f.preview(2);check(d.legacy.effects.size()==2,"reselecting current intensity tests it again");
        f.preview(0);check(d.legacy.effects.size()==3,"rapid explicit previews are not blocked by gameplay cooldown");
        check(d.legacy.effects.get(0).amplitude==255&&d.legacy.effects.get(2).amplitude==80,"selected strength reaches shared output path");
        check(d.getSharedPreferences("controls",0).getInt(ENABLED,-1)==0,"preview does not enable gameplay haptics");
        check(d.getSharedPreferences("controls",0).getInt(STRENGTH,-1)==0,"selected strength persists");
        check(Toast.messages.stream().anyMatch(s->s.contains("请求")),"preview states request sent, not proof motor moved");
        f.entry();check(d.legacy.effects.size()==3,"disabled gameplay stays silent after preview");
        Device on=new Device();Fixture g=new Fixture(on,35,true);g.preview(1);g.entry();
        check(on.legacy.effects.size()==2,"preview must not consume gameplay entry cooldown");
    }
    private static void apiRouting()throws Exception{
        for(int api:new int[]{26,30,31,32,33,35}){
            Device d=new Device();d.managerPresent=true;d.getContentResolver().hapticFeedbackEnabled=0;
            Fixture f=new Fixture(d,api,true);f.entry();
            Vibrator selected=api>=31?d.modern:d.legacy;
            check(selected.effects.size()==1,"correct vibrator service selected for API "+api);
            check((api>=31?d.legacy:d.modern).effects.isEmpty(),"one request, one backend");
            if(api>=33){
                check(selected.vibrationAttributes.size()==1&&selected.attributes.isEmpty(),"modern vibration attributes on API "+api);
                check(selected.vibrationAttributes.get(0).getUsage()==VibrationAttributes.USAGE_MEDIA,"game state cue classified as media");
                check(selected.vibrationAttributes.get(0).getFlags()==0,"no bypass of interruption policy");
            }else check(selected.attributes.get(0).getUsage()==AudioAttributes.USAGE_GAME,"older API game usage");
            check(selected.effects.get(0).duration==35,"medium cue has a distinct brief pulse");
        }
        Device noLegacy=new Device();noLegacy.managerPresent=true;noLegacy.legacyMissing=true;
        Fixture f=new Fixture(noLegacy,35,true);f.entry();check(noLegacy.modern.effects.size()==1,"manager works without legacy service");
        Device emptyDefault=new Device();emptyDefault.managerPresent=true;emptyDefault.modern.present=false;
        new Fixture(emptyDefault,35,true).entry();check(emptyDefault.legacy.effects.size()==1,"unavailable manager default falls back to legacy service");
    }
    private static void failuresAndRetry()throws Exception{
        Device absent=new Device();absent.legacyMissing=true;Fixture f=new Fixture(absent,35,true);
        f.preview(1);check(Toast.messages.stream().anyMatch(s->s.contains("未获取")),"no service has visible preview diagnostic");
        f.entry();check((Boolean)get(f.view,"stickRun"),"unavailable haptic still leaves movement functional");
        Device denied=new Device();denied.legacy.denyVibrate=true;Fixture g=new Fixture(denied,35,true);
        g.preview(1);check(Toast.messages.stream().anyMatch(s->s.contains("拒绝")),"permission denial shown for manual test");
        denied.legacy.denyVibrate=false;g.preview(1);
        check(denied.legacy.effects.size()==1,"explicit retry recovers after temporary rejection");
        Device fallback=new Device();fallback.legacy.amplitudeControl=false;Fixture h=new Fixture(fallback,32,false);
        for(int level=0;level<3;level++)h.preview(level);
        for(int i=0;i<3;i++){
            VibrationEffect effect=fallback.legacy.effects.get(i);
            check(effect.amplitude==VibrationEffect.DEFAULT_AMPLITUDE,"no unsupported amplitude requested");
            check(effect.duration==new long[]{20,35,50}[i],"preview and gameplay use same per-level duration");
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0&&args[0].equals("gate"))legacyGate();
        else if(args.length>0&&args[0].equals("preview"))previews();
        else{legacyGate();previews();apiRouting();failuresAndRetry();}
        System.out.println("PASS: "+checks+" sprint haptic compatibility and preview assertions");
    }
}
