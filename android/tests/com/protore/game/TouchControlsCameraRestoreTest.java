package com.protore.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.libsdl.app.SDLActivity;

/** Real touch/settings/input paths with deterministic time and recording SDL doubles. */
public final class TouchControlsCameraRestoreTest {
    private static int checks;
    private static void check(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
    private static Object get(Object o,String n)throws Exception {
        Class<?> owner=o instanceof TouchControls?TouchControls.class:o.getClass();
        Field f=owner.getDeclaredField(n);f.setAccessible(true);return f.get(o);
    }
    private static void set(Object o,String n,Object v)throws Exception {
        Class<?> owner=o instanceof TouchControls?TouchControls.class:o.getClass();
        Field f=owner.getDeclaredField(n);f.setAccessible(true);f.set(o,v);
    }
    private static Object call(Object o,String n,Class<?>[] t,Object... a)throws Exception {
        Class<?> owner=o instanceof TouchControls?TouchControls.class:o.getClass();
        Method m=owner.getDeclaredMethod(n,t);m.setAccessible(true);return m.invoke(o,a);
    }
    private static final class Task {
        final Runnable work;final long at;
        Task(Runnable work,long at){this.work=work;this.at=at;}
    }
    private static final class ScheduledControls extends TouchControls {
        final List<Task> queue=new ArrayList<>();
        ScheduledControls(Context context){super(context);}
        @Override public boolean postDelayed(Runnable work,long delay){
            if(queue!=null)queue.add(new Task(work,SystemClock.uptimeMillis()+delay));
            return true;
        }
        @Override public boolean removeCallbacks(Runnable work){
            if(queue!=null)queue.removeIf(task->task.work==work);return true;
        }
        void advance(long now){
            int steps=0;
            while(true){
                Task first=null;for(Task task:queue)if(task.at<=now&&(first==null||task.at<first.at))first=task;
                if(first==null)break;
                if(++steps>1000)throw new AssertionError("UI queue does not settle");
                queue.remove(first);SystemClock.now=first.at;first.work.run();
            }
            SystemClock.now=now;
        }
    }
    private static ScheduledControls scheduledControls()throws Exception {
        SystemClock.now=0;Context context=new Context();
        context.getSharedPreferences("controls",0).edit().putInt("ui_auto_camera_restore",1)
                .putInt("ui_camera_restore_seconds",0).apply();
        ScheduledControls c=new ScheduledControls(context);
        set(c,"gameMode",true);set(c,"viewAttached",true);set(c,"vibrate",false);
        c.updateEngineMode(EngineUiMode.GAME,0);c.updateEngineMode(EngineUiMode.GAME,50);
        SDLActivity.reset();return c;
    }
    private static void queuedRestoreSurvivesTransientMenu()throws Exception {
        ScheduledControls c=scheduledControls();moveCamera(c,100);
        c.advance(200);c.updateEngineMode(EngineUiMode.MENU,200);
        check((Boolean)get(c,"gameMode"),"one menu sample does not change visible game controls");
        c.advance(250);c.updateEngineMode(EngineUiMode.GAME,250);
        c.advance(300);c.updateEngineMode(EngineUiMode.GAME,300);
        c.advance(1099);check(xEvents(true)==0,"queued restore waits for the original deadline");
        c.advance(1100);check(xEvents(true)==1,"single rejected menu sample must not silently cancel queued restore");
        c.advance(1180);check(xEvents(false)==1,"UI queue releases the automatic X pulse");
        c.advance(5000);check(xEvents(true)==1,"queued restore remains one-shot");
    }
    private static void queuedConfirmedMenuAndMotion()throws Exception {
        ScheduledControls c=scheduledControls();moveCamera(c,100);
        c.advance(200);c.updateEngineMode(EngineUiMode.MENU,200);
        c.advance(250);c.updateEngineMode(EngineUiMode.MENU,250);
        check(!(Boolean)get(c,"gameMode"),"consecutive menu samples still leave game mode");
        c.advance(1200);check(xEvents(true)==0,"confirmed menu cancels scheduled X");
        c.updateEngineMode(EngineUiMode.GAME,1200);c.updateEngineMode(EngineUiMode.GAME,1250);
        c.advance(2000);check(xEvents(true)==0,"returning to game does not replay cancelled X");
        moveCamera(c,2000);c.advance(2500);moveCamera(c,2500);
        c.advance(3000);check(xEvents(true)==0,"queue removes the old deadline after a new gesture");
        c.advance(3500);check(xEvents(true)==1,"new gesture deadline fires on the real scheduled callback");
        c.advance(3580);check(xEvents(false)==1,"scheduled X release remains balanced");
    }
    private static void characterMovementStartsRestore()throws Exception {
        for(boolean fixed:new boolean[]{false,true})for(int seconds=1;seconds<=5;seconds++){
            ScheduledControls c=scheduledControls();
            set(c,"fixedStick",fixed);set(c,"autoRun",true);
            Object option=call(c,"setting",new Class<?>[]{String.class},"ui_camera_restore_seconds");
            call(c,"changeSetting",new Class<?>[]{option.getClass(),int.class},option,seconds-1);
            float sx=fixed?(Float)get(c,"stickHomeX"):200;
            float sy=fixed?(Float)get(c,"stickHomeY"):700;
            float radius=(Float)get(c,"stickR");
            event(c,0,1,sx,sy);event(c,2,1,sx+radius*.1f,sy);
            c.advance(10000);check(xEvents(true)==0,"joystick deadzone never arms restore");
            event(c,2,1,sx,sy-radius*1.2f);
            long deadline=10000+seconds*1000L;
            c.advance(deadline-1);
            event(c,2,1,sx+radius*1.3f,sy-radius*.6f);
            check(xEvents(true)==0,"moving waits the selected interval");
            c.advance(deadline);check(xEvents(true)==1,"character movement alone starts automatic X");
            check((Boolean)get(c,"shiftDown"),"automatic X does not release edge sprint");
            c.advance(deadline+80);check(xEvents(false)==1,"movement-triggered X releases normally");
            for(int i=1;i<=3;i++){c.advance(deadline+1000L*i);event(c,2,1,sx-radius,sy);}
            c.advance(deadline+10000);check(xEvents(true)==1,"held movement and direction changes never repeat X");
            event(c,1,1,sx-radius,sy);event(c,0,2,sx,sy);event(c,2,2,sx,sy-radius);
            c.advance(deadline+10000+seconds*1000L);
            check(xEvents(true)==2,"a new movement after release can trigger another restore");
            c.releaseInputs();
        }
    }
    private static void cameraMovementKeepsPriority()throws Exception {
        ScheduledControls c=scheduledControls();
        event(c,0,1,200,700);event(c,2,1,200,600);
        c.advance(500);
        c.onTouchEvent(new MotionEvent(5,1,new int[]{1,9},new float[]{200,800},new float[]{600,400}));
        c.onTouchEvent(new MotionEvent(2,0,new int[]{1,9},new float[]{200,810},new float[]{600,402}));
        c.onTouchEvent(new MotionEvent(6,1,new int[]{1,9},new float[]{200,810},new float[]{600,402}));
        c.advance(1000);check(xEvents(true)==0,"manual camera delays movement-triggered restore");
        event(c,2,1,200,700);event(c,2,1,200,600);
        c.advance(1499);check(xEvents(true)==0,"restarting movement does not shorten camera wait");
        c.advance(1500);check(xEvents(true)==1,"restarting movement does not postpone camera deadline");
        c.releaseInputs();

        c=scheduledControls();moveCamera(c,0);c.advance(500);
        event(c,0,1,200,700);event(c,2,1,200,600);
        c.advance(1000);check(xEvents(true)==1,"movement does not replace an existing camera countdown");
        c.releaseInputs();
    }
    private static Object button(TouchControls c,String label)throws Exception {
        for(Object b:(Object[])get(c,"buttons"))if(label.equals(get(b,"label")))return b;
        throw new AssertionError(label);
    }
    private static float x(Object b)throws Exception{return (Float)get(b,"cx");}
    private static float y(Object b)throws Exception{return (Float)get(b,"cy");}
    private static void event(TouchControls c,int action,int id,float x,float y) {
        c.onTouchEvent(new MotionEvent(action,0,new int[]{id},new float[]{x},new float[]{y}));
    }
    private static TouchControls controls(int seconds,boolean enabled)throws Exception {
        SystemClock.now=0;Context context=new Context();
        context.getSharedPreferences("controls",0).edit().putInt("ui_auto_camera_restore",enabled?1:0)
                .putInt("ui_camera_restore_seconds",seconds-1).apply();
        TouchControls c=new TouchControls(context);
        set(c,"gameMode",true);set(c,"viewAttached",true);set(c,"vibrate",false);
        SDLActivity.reset();return c;
    }
    private static void moveCamera(TouchControls c,long now)throws Exception {
        SystemClock.now=now;event(c,0,8,800,400);event(c,2,8,810,402);event(c,1,8,810,402);
    }
    private static void tick(TouchControls c,long now)throws Exception {
        SystemClock.now=now;((Runnable)get(c,"cameraRestoreTick")).run();
    }
    private static int xEvents(boolean down){
        int n=0;for(String s:SDLActivity.keys)if(s.equals((down?"down:":"up:")+KeyEvent.KEYCODE_X))n++;return n;
    }
    private static void timerContract(){
        CameraRestoreTimer t=new CameraRestoreTimer();t.moved(0);
        check(t.nextDelay(99999)==-1&&!t.consume(99999),"disabled timer never arms");
        for(int seconds=1;seconds<=5;seconds++){
            t.configure(true,seconds);check(t.nextDelay(0)==-1,"enabling alone never restores");
            t.moved(100);check(t.nextDelay(100)==seconds*1000L,"exact selected delay");
            check(!t.consume(seconds*1000L+99),"no early trigger");
            check(t.consume(seconds*1000L+100),"trigger at selected deadline");
            check(!t.consume(999999)&&t.nextDelay(999999)==-1,"not a periodic timer");
        }
        t.configure(true,2);t.moved(0);t.moved(1500);
        check(!t.consume(2000)&&t.consume(3500),"fresh motion postpones restore");
        t.moved(4000);t.configure(false,2);check(!t.consume(9000),"disable cancels pending restore");
        t.configure(true,0);t.moved(0);check(t.nextDelay(0)==1000,"lower bound");
        t.configure(true,99);t.moved(0);check(t.nextDelay(0)==5000,"upper bound");
        t.cancel();check(t.nextDelay(9999)==-1,"cancel discards deadline");
    }
    private static void defaultsAndSettings()throws Exception {
        TouchControls c=controls(3,false);Object b=button(c,"恢复视角");
        check((Integer)get(b,"keycode")==KeyEvent.KEYCODE_X,"restore maps to X");
        check(!(Boolean)get(b,"quickPower")&&!(Boolean)get(b,"custom")
                &&(Integer)get(b,"displayMode")==TouchControls.DISPLAY_GAME,"normal game-mode default control");
        check(!(Boolean)get(b,"cameraDrag")&&!(Boolean)get(b,"wheel"),"restore does not immediately drag camera away");
        event(c,0,5,x(b),y(b));event(c,1,5,x(b),y(b));
        check(xEvents(true)==1&&xEvents(false)==1,"default button emits balanced X");
        moveCamera(c,100);tick(c,99999);check(xEvents(true)==1,"auto is off by default");
        SettingsTestDriver.category(c,2);
        AdaptiveSettingsPanel.Hit toggle=SettingsTestDriver.row(c,"ui_auto_camera_restore");
        SettingsTestDriver.tap(c,toggle.field.centerX(),toggle.field.centerY());
        SettingsTestDriver.choose(c,"ui_camera_restore_seconds",4);
        TouchControls restored=new TouchControls(c.getContext());
        CameraRestoreTimer t=(CameraRestoreTimer)get(restored,"cameraRestoreTimer");t.moved(0);
        check(t.nextDelay(0)==5000,"enabled and five-second setting survive view recreation");
        RectF hot=(RectF)get(c,"gearRect");check(hot.width()==44&&hot.height()==44,"gear keeps 44dp target");
        Canvas canvas=new Canvas();call(c,"drawGear",new Class<?>[]{Canvas.class},canvas);
        check(canvas.bitmaps==1&&canvas.lines==0,"gear uses cached silhouette instead of spokes");
        check(((Map<?,?>)get(c,"cache")).containsKey("settings-gear:1.0"),"gear is cached");
    }
    private static void oneShotThroughTouch()throws Exception {
        for(int seconds=1;seconds<=5;seconds++){
            TouchControls c=controls(seconds,true);tick(c,99999);
            check(xEvents(true)==0,"starting game alone does not trigger X");
            moveCamera(c,100);tick(c,100+seconds*1000L-1);check(xEvents(true)==0,"no early X");
            tick(c,100+seconds*1000L);check(xEvents(true)==1&&xEvents(false)==0,"X stays down across frames");
            ((Runnable)get(c,"autoRestoreRelease")).run();check(xEvents(false)==1,"scheduled X release");
            tick(c,999999);check(xEvents(true)==1,"no repeated X after one gesture");
        }
        TouchControls c=controls(2,true);moveCamera(c,0);moveCamera(c,1500);
        tick(c,2000);check(xEvents(true)==0,"continued camera input restarts countdown");
        tick(c,3500);check(xEvents(true)==1,"last motion sets deadline");
    }
    private static void exclusions()throws Exception {
        for(String state:new String[]{"menu","settings","editing","focus","detach","wheel","cancel"}){
            TouchControls c=controls(1,true);moveCamera(c,0);
            if(state.equals("menu")){c.updateEngineMode(EngineUiMode.MENU,100);c.updateEngineMode(EngineUiMode.MENU,150);}
            if(state.equals("settings"))set(c,"panelOpen",true);
            if(state.equals("editing"))call(c,"startEditing",new Class<?>[]{});
            if(state.equals("focus"))c.onWindowFocusChanged(false);
            if(state.equals("detach"))c.onDetachedFromWindow();
            if(state.equals("wheel")){Object b=button(c,"能力");event(c,0,5,x(b),y(b));event(c,2,5,x(b)+10,y(b)+10);}
            if(state.equals("cancel"))event(c,3,8,800,400);
            tick(c,2000);check(xEvents(true)==0,state+" suppresses restore");
            c.releaseInputs();set(c,"panelOpen",false);set(c,"editing",false);set(c,"gameMode",true);
            set(c,"viewAttached",true);c.onWindowFocusChanged(true);tick(c,3000);
            check(xEvents(true)==0,state+" does not replay a cancelled restore");
        }
        TouchControls c=controls(1,true);Object b=button(c,"能力");
        event(c,0,5,x(b),y(b));event(c,2,5,x(b)+10,y(b)+10);event(c,1,5,x(b)+10,y(b)+10);
        tick(c,5000);check(xEvents(true)==0,"wheel selection does not arm camera timer");
    }
    private static void manualOwnership()throws Exception {
        TouchControls c=controls(1,true);Object b=button(c,"恢复视角");moveCamera(c,0);
        event(c,0,5,x(b),y(b));event(c,1,5,x(b),y(b));tick(c,5000);
        check(xEvents(true)==1&&xEvents(false)==1,"manual X cancels pending auto restore");
        moveCamera(c,6000);tick(c,7000);event(c,0,5,x(b),y(b));
        ((Runnable)get(c,"autoRestoreRelease")).run();
        check(xEvents(true)==2&&xEvents(false)==1,"manual X inherits active pulse without early release");
        event(c,1,5,x(b),y(b));check(xEvents(false)==2,"manual release ends inherited pulse");
        moveCamera(c,8000);tick(c,9000);c.onWindowFocusChanged(false);
        check(xEvents(true)==3&&xEvents(false)==3,"focus loss releases active auto X");
        ((Runnable)get(c,"autoRestoreRelease")).run();check(xEvents(false)==3,"stale release does not issue duplicate up");
    }
    private static void customXOwnership()throws Exception {
        TouchControls c=controls(1,true);Object restore=button(c,"恢复视角");
        call(c,"addCustomButton",new Class<?>[]{int.class,int[].class},2,new int[]{KeyEvent.KEYCODE_X,KeyEvent.KEYCODE_E});
        Object custom=get(c,"selected");
        event(c,0,5,x(restore),y(restore));
        c.onTouchEvent(new MotionEvent(5,1,new int[]{5,9},new float[]{x(restore),x(custom)},new float[]{y(restore),y(custom)}));
        check(xEvents(true)==1&&xEvents(false)==0,"builtin and custom X share one held native key");
        c.onTouchEvent(new MotionEvent(6,0,new int[]{5,9},new float[]{x(restore),x(custom)},new float[]{y(restore),y(custom)}));
        check(xEvents(false)==0,"releasing builtin X preserves custom chord X");
        event(c,1,9,x(custom),y(custom));
        check(xEvents(false)==1&&SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_E),"last chord release frees X and its other key");
        set(c,"selected",restore);call(c,"deleteSelectedButton",new Class<?>[]{});
        call(c,"saveLayout",new Class<?>[]{});
        TouchControls reloaded=new TouchControls(c.getContext());
        check((Boolean)get(button(reloaded,"恢复视角"),"removed"),"new builtin removal persists in layout schema 4");
    }
    private static void layoutMigration()throws Exception {
        for(int schema=1;schema<=3;schema++)for(int slot=-1;slot<3;slot++){
            Context context=new Context();SharedPreferences prefs=context.getSharedPreferences("controls",0);
            String prefix=slot<0?"":"layout_slot_"+slot+"_";
            String def=schema==1?"1|2|2|2:33|3:29,51":schema==2?"2|2|2|10:2:33|11:3:29,51":"3|2|2|10:2:0:33|11:3:2:29,51";
            prefs.edit().putString(prefix+"button_definitions",def).putBoolean(prefix+"saved",true)
                    .putFloat(prefix+"pos18x",.36f).putFloat(prefix+"pos18y",.41f).putFloat(prefix+"size18",1.4f)
                    .putFloat(prefix+"alpha18",.6f).putFloat(prefix+"hit18",1.25f).putBoolean(prefix+"hidden18",true)
                    .putFloat(prefix+"pos19x",.63f).putFloat(prefix+"pos19y",.72f).apply();
            TouchControls c=new TouchControls(context);if(slot>=0)call(c,"loadLayoutSlot",new Class<?>[]{int.class},slot);
            Object[] buttons=(Object[])get(c,"buttons");Object restore=button(c,"恢复视角");
            check(buttons.length==21&&buttons[18]==restore,"old layout migrates to 19 defaults plus two customs");
            check((Float)get(restore,"customX")==-1&&!(Boolean)get(restore,"hidden")&&!(Boolean)get(restore,"removed"),"new default never inherits old custom properties");
            Object custom=buttons[19];
            check((Float)get(custom,"customX")==.36f&&(Float)get(custom,"customY")==.41f
                    &&(Float)get(custom,"size")==1.4f&&(Float)get(custom,"opacityFactor")==.6f
                    &&(Float)get(custom,"hitScale")==1.25f&&(Boolean)get(custom,"hidden"),"all first-custom properties survive migration");
            check((Float)get(buttons[20],"customX")==.63f&&(Float)get(buttons[20],"customY")==.72f,"second custom maps correctly");
            check((Boolean)get(button(c,"返回"),"removed"),"old builtin removal is preserved after Esc label rename");
            if(slot<0)call(c,"saveLayout",new Class<?>[]{});else call(c,"saveLayoutSlot",new Class<?>[]{int.class},slot);
            check(prefs.getString(prefix+"button_definitions","").startsWith("4|"),"save uses layout schema 4");
            call(c,"readLayout",new Class<?>[]{String.class},prefix);
            check((Float)get(((Object[])get(c,"buttons"))[19],"customX")==.36f,"new schema is not migrated twice");
        }
    }
    public static void main(String[] args)throws Exception {
        characterMovementStartsRestore();cameraMovementKeepsPriority();
        queuedRestoreSurvivesTransientMenu();
        queuedConfirmedMenuAndMotion();
        timerContract();defaultsAndSettings();oneShotThroughTouch();exclusions();manualOwnership();customXOwnership();layoutMigration();
        System.out.println("PASS: "+checks+" camera restore assertions (X, timer, settings, cancellation, layouts, gear)");
    }
}
