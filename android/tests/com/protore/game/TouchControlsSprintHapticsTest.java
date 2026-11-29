package com.protore.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.media.AudioAttributes;
import android.os.SystemClock;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.VibrationAttributes;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.util.List;
import org.libsdl.app.SDLActivity;

/** Real joystick events and settings gestures, with a recording Android vibration service. */
public final class TouchControlsSprintHapticsTest {
    private static int checks;
    private static final String ENABLED = "ui_edge_sprint_haptic", STRENGTH = "ui_edge_sprint_haptic_strength";
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static Object get(Object owner, String name) throws Exception {
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    private static void set(Object owner, String name, Object value) throws Exception {
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);f.set(owner,value);
    }
    private static float number(Object owner,String name)throws Exception{return (Float)get(owner,name);}
    private static final class Device extends Context {
        final Vibrator motor=new Vibrator(); boolean serviceMissing;
        public Object getSystemService(String name) {
            return Context.VIBRATOR_SERVICE.equals(name)?(serviceMissing?null:motor):super.getSystemService(name);
        }
    }
    private static final class Fixture {
        final Device device; final TouchControls view; final float x,y,r;
        Fixture()throws Exception{this(new Device());}
        Fixture(Device device)throws Exception{
            this.device=device;
            device.getSharedPreferences("controls",0).edit().putInt("ui_vibrate",0).putInt("ui_stick_mode",1)
                .putInt("ui_stick_run",1).apply();
            view=new TouchControls(device);set(view,"gameMode",true);
            x=number(view,"stickHomeX");y=number(view,"stickHomeY");r=number(view,"stickR");
            SystemClock.now=1000;SDLActivity.reset();
        }
        void start(){single(view,0,1,x,y);}
        void move(float distance){single(view,2,1,x+r*distance,y);}
        void up(){single(view,1,1,x,y);}
        int pulses(){return device.motor.effects.size();}
        boolean sprint()throws Exception{return (Boolean)get(view,"stickRun");}
    }
    private static void event(TouchControls c,int action,int index,int[] ids,float[] xs,float[] ys){
        c.onTouchEvent(new MotionEvent(action,index,ids,xs,ys));
    }
    private static void single(TouchControls c,int action,int id,float x,float y){event(c,action,0,new int[]{id},new float[]{x},new float[]{y});}
    private static AdaptiveSettingsPanel.Option option(TouchControls view,String key)throws Exception{
        for(Object o:(Object[])get(view,"touchSettings"))if(key.equals(((AdaptiveSettingsPanel.Option)o).key()))return (AdaptiveSettingsPanel.Option)o;
        throw new AssertionError("setting missing: "+key);
    }
    private static void choose(TouchControls view,String key,int index)throws Exception{
        AdaptiveSettingsPanel p=(AdaptiveSettingsPanel)get(view,"settingsPanel");p.selectCategory(2);
        // Scroll the actual panel until the selected row is inside its clipped touch area.
        for(int attempt=0;attempt<20;attempt++){
            p.draw(new Canvas(),736,552,1,new float[]{0,0,0,0});AdaptiveSettingsPanel.Hit row=null;
            for(AdaptiveSettingsPanel.Hit hit:p.hits)if(hit.option!=null&&key.equals(hit.option.key()))row=hit;
            check(row!=null,"haptic option appears in touch category");
            if(row.field.centerY()>=p.content.top&&row.field.centerY()<=p.content.bottom){
                tap(p,row.field.centerX(),row.field.centerY());
                if(option(view,key).choices().length==2)return;
                p.draw(new Canvas(),736,552,1,new float[]{0,0,0,0});
                check(p.popupHits.size()==3,"three intensity choices");
                AdaptiveSettingsPanel.Hit item=p.popupHits.get(index);tap(p,item.rect.centerX(),item.rect.centerY());return;
            }
            tapScroll(p,p.content.centerX(),p.content.bottom-5,p.content.top+5);
        }
        throw new AssertionError("could not reach setting: "+key);
    }
    private static void tap(AdaptiveSettingsPanel p,float x,float y){
        p.touch(new MotionEvent(0,0,new int[]{9},new float[]{x},new float[]{y}));
        p.touch(new MotionEvent(1,0,new int[]{9},new float[]{x},new float[]{y}));
    }
    private static void tapScroll(AdaptiveSettingsPanel p,float x,float y,float end){
        p.touch(new MotionEvent(0,0,new int[]{9},new float[]{x},new float[]{y}));
        p.touch(new MotionEvent(2,0,new int[]{9},new float[]{x},new float[]{end}));
        p.touch(new MotionEvent(1,0,new int[]{9},new float[]{x},new float[]{end}));
    }
    private static void transitions()throws Exception{
        Fixture f=new Fixture();
        check(option(f.view,ENABLED).index()==1&&option(f.view,STRENGTH).index()==1,"default enabled/medium");
        check(!option(f.view,ENABLED).needsRestart()&&!option(f.view,STRENGTH).needsRestart(),"haptics apply immediately");
        f.start();f.move(.90f);check(!f.sprint()&&f.pulses()==0,"walking does not vibrate");
        f.move(.96f);check(f.sprint()&&f.pulses()==1,"crossing threshold triggers once");
        check(SDLActivity.keys.contains("down:"+KeyEvent.KEYCODE_SHIFT_LEFT),"sprint input still sent");
        for(int i=0;i<20;i++){SystemClock.now+=100;f.move(i%2==0?.94f:1.10f);}
        check(f.pulses()==1,"sustained sprint and near-edge jitter never repeat");
        f.move(.86f);check(f.sprint()&&f.pulses()==1,"release hysteresis retained");
        f.move(.84f);check(!f.sprint()&&f.pulses()==1,"retracting does not vibrate");
        f.move(.96f);check(f.sprint()&&f.pulses()==2,"intentional re-entry vibrates again");
        f.move(.5f);SystemClock.now+=100;f.move(1);check(f.sprint()&&f.pulses()==2,"rapid re-entry sends sprint but debounces vibration");
        f.move(.5f);SystemClock.now+=250;f.move(1);check(f.pulses()==3,"later new crossing allowed");
        f.up();check(!f.sprint()&&f.pulses()==3,"finger up releases sprint silently");
        f.start();f.move(1);single(f.view,3,1,f.x,f.y);check(!f.sprint(),"cancel releases sprint");
        int before=f.pulses();f.view.releaseInputs();check(f.pulses()==before,"releaseAll never creates feedback");
        f.start();SystemClock.now+=300;f.move(1);before=f.pulses();f.view.onWindowFocusChanged(false);
        check(!f.sprint()&&f.pulses()==before,"background release does not vibrate");
    }
    private static void settingsAndStrength()throws Exception{
        Fixture f=new Fixture();SharedPreferences prefs=f.device.getSharedPreferences("controls",0);
        choose(f.view,ENABLED,0);check(option(f.view,ENABLED).index()==0&&prefs.getInt(ENABLED,-1)==0,"dedicated switch saves off");
        f.start();f.move(1);check(f.sprint()&&f.pulses()==0,"disabled haptics leave sprint functional");f.up();
        choose(f.view,ENABLED,1);check(option(f.view,ENABLED).index()==1,"dedicated switch re-enables immediately");
        int[] amplitudes={80,160,255};long[] durations={20,35,50};
        for(int level:new int[]{0,2,1}){
            choose(f.view,STRENGTH,level);check(option(f.view,STRENGTH).index()==level,"intensity choice applied");
            check(prefs.getInt(STRENGTH,-1)==level,"intensity saved");
            SystemClock.now+=300;f.start();f.move(1);
            VibrationEffect effect=f.device.motor.effects.get(f.pulses()-1);
            check(effect.amplitude==amplitudes[level]&&effect.duration==durations[level],"selected amplitude and duration sent to Android");
            VibrationAttributes attr=f.device.motor.vibrationAttributes.get(f.pulses()-1);
            check(attr.getUsage()==VibrationAttributes.USAGE_MEDIA,"game state feedback usage set");
            f.up();TouchControls recreated=new TouchControls(f.device);
            check(option(recreated,STRENGTH).index()==level&&option(recreated,ENABLED).index()==1,"preferences survive recreation");
        }
        check(!(Boolean)get(f.view,"vibrate")&&f.pulses()>0,"sprint feedback independent of ordinary button feedback");
        check(!(Boolean)get(f.view,"restartNeeded"),"no restart required for either option");
    }
    private static void deviceFallbacks()throws Exception{
        Device device=new Device();device.motor.amplitudeControl=false;Fixture f=new Fixture(device);
        for(int level=0;level<3;level++){
            choose(f.view,STRENGTH,level);SystemClock.now+=300;f.start();f.move(1);f.up();
            VibrationEffect effect=device.motor.effects.get(f.pulses()-1);
            check(effect.amplitude==VibrationEffect.DEFAULT_AMPLITUDE,"unsupported amplitude uses default");
            check(effect.duration==new long[]{20,35,50}[level],"duration distinguishes fallback intensity");
        }
        for(int mode=0;mode<5;mode++){
            Device d=new Device();if(mode==0)d.serviceMissing=true;if(mode==1)d.motor.present=false;
            if(mode==2)d.getContentResolver().hapticFeedbackEnabled=0;if(mode==3)d.motor.denyVibrate=true;
            if(mode==4)d.getContentResolver().denySettings=true;
            Fixture absent=new Fixture(d);absent.start();absent.move(1);
            int expected=(mode==2||mode==4)?1:0;
            check(absent.sprint()&&absent.pulses()==expected,"legacy settings do not block game haptics; unavailable/denied keeps input working: "+mode);
        }
        Device off=new Device();off.getContentResolver().hapticFeedbackEnabled=0;Fixture resume=new Fixture(off);
        resume.start();resume.move(1);check(resume.pulses()==1,"legacy touch feedback setting does not suppress game cue");
        off.getContentResolver().hapticFeedbackEnabled=1;resume.move(1);
        check(resume.pulses()==1,"changing a legacy setting during sprint does not create a new entry");
        SystemClock.now+=300;resume.move(.5f);resume.move(1);check(resume.pulses()==2,"next entry still triggers game cue");
        Fixture zero=new Fixture();SystemClock.now=0;zero.start();zero.move(1);
        check(zero.pulses()==1,"first entry is allowed at uptime zero");
        zero.move(.5f);SystemClock.now=249;zero.move(1);check(zero.pulses()==1,"249ms crossing remains throttled");
        zero.move(.5f);SystemClock.now=250;zero.move(1);check(zero.pulses()==2,"250ms crossing is allowed");
        for(int saved:new int[]{-10,20}){
            Device invalid=new Device();invalid.getSharedPreferences("controls",0).edit().putInt(STRENGTH,saved).apply();
            Fixture bound=new Fixture(invalid);bound.start();bound.move(1);
            check(bound.device.motor.effects.get(0).amplitude==(saved<0?80:255),"invalid stored strength stays within supported bounds");
        }
    }
    private static void manualAndHiddenStick()throws Exception{
        Fixture f=new Fixture();Object sprint=null;
        for(Object button:(Object[])get(f.view,"buttons"))if("冲刺".equals(get(button,"label")))sprint=button;
        float bx=number(sprint,"cx"),by=number(sprint,"cy");
        single(f.view,0,2,bx,by);check(f.pulses()==0,"manual sprint key does not emit edge feedback");
        event(f.view,5,1,new int[]{2,1},new float[]{bx,f.x},new float[]{by,f.y});
        event(f.view,2,0,new int[]{2,1},new float[]{bx,f.x+f.r},new float[]{by,f.y});
        check(f.sprint()&&f.pulses()==0,"held manual sprint suppresses redundant edge feedback");f.view.releaseInputs();
        set(f.view,"stickHidden",true);SystemClock.now+=300;f.start();f.move(1);
        check(f.sprint()&&f.pulses()==1,"hidden but usable stick retains edge feedback");
        f.up();set(f.view,"autoRun",false);SystemClock.now+=300;f.start();f.move(2);
        check(!f.sprint()&&f.pulses()==1,"disabled edge sprint never emits feedback");
    }
    private static void thresholdRange()throws Exception{
        for(float threshold:new float[]{.5f,1,1.25f,1.5f,1.75f,2}){
            Fixture f=new Fixture();set(f.view,"sprintThreshold",threshold);f.start();
            f.move(threshold-.02f);check(!f.sprint()&&f.pulses()==0,"feedback respects configured threshold");
            f.move(threshold+.02f);check(f.sprint()&&f.pulses()==1,"extended raw travel triggers correct edge");
            f.view.releaseInputs();
        }
    }
    public static void main(String[] args)throws Exception{
        transitions();settingsAndStrength();deviceFallbacks();manualAndHiddenStick();thresholdRange();
        System.out.println("PASS: "+checks+" edge sprint haptic assertions (real touch transitions, settings, device fallbacks)");
    }
}
