package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import org.libsdl.app.SDLActivity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Production view/input checks using recording Canvas/SDL doubles and an explicit monotonic clock. */
public final class TouchControlsIdleHideTest {
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Object get(Object o,String key)throws Exception{Field f=TouchControls.class.getDeclaredField(key);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String key,Object value)throws Exception{Field f=TouchControls.class.getDeclaredField(key);f.setAccessible(true);f.set(o,value);}
    private static Object call(Object o,String name,Class<?>[] types,Object...args)throws Exception{
        Method m=TouchControls.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(o,args);
    }
    private static float alpha(TouchControls c,long now)throws Exception{return (Float)call(c,"controlFadeAlpha",new Class<?>[]{long.class},now);}
    private static Canvas draw(TouchControls c)throws Exception{Canvas canvas=new Canvas();call(c,"onDraw",new Class<?>[]{Canvas.class},canvas);return canvas;}
    private static TouchControls controls(Context context)throws Exception{
        TouchControls c=new TouchControls(context);set(c,"gameMode",true);set(c,"vibrate",false);set(c,"showFps",false);SDLActivity.reset();return c;
    }
    private static void touch(TouchControls c,int action,int index,int[] ids,float[] xs,float[] ys){c.onTouchEvent(new MotionEvent(action,index,ids,xs,ys));}
    private static void one(TouchControls c,int action,int id,float x,float y){touch(c,action,0,new int[]{id},new float[]{x},new float[]{y});}
    public static void main(String[] args)throws Exception{
        SystemClock.now=0;
        TouchControls defaults=controls(new Context());boolean mode=false,idle=false;
        for(Object s:(Object[])get(defaults,"settings")){
            Field k=s.getClass().getDeclaredField("key");k.setAccessible(true);
            mode|="ui_hide_mode_button".equals(k.get(s));idle|="ui_auto_hide_seconds".equals(k.get(s));
        }
        check(mode && idle,"general settings provide mode-button hide and 0-to-5-second idle hide");
        check(alpha(defaults,999999)==1,"default idle hide is disabled");
        Context context=new Context();context.getSharedPreferences("controls",0).edit().putInt("ui_hide_mode_button",1).putInt("ui_auto_hide_seconds",2).apply();
        TouchControls c=controls(context);
        check(!draw(c).texts.contains("游戏"),"permanently hidden mode pill is not drawn");
        RectF pill=(RectF)get(c,"modeRect");
        one(c,0,1,pill.centerX(),pill.centerY());one(c,1,1,pill.centerX(),pill.centerY());
        check((Boolean)get(c,"gameMode") && (Integer)get(c,"modePointer")==-1,"hidden mode pill leaves no toggle hit area");
        check(alpha(c,1999)==1 && alpha(c,2000)==1,"idle countdown reaches chosen threshold before fading");
        check(Math.abs(alpha(c,2090)-.5f)<.01f,"idle fade has a real intermediate opacity");
        check(alpha(c,2180)==0,"all idle controls fully disappear after short fade");
        SystemClock.now=2090;Canvas fading=draw(c);
        check(fading.bitmaps>1 && fading.layerAlphas.size()==1
              && fading.layerAlphas.get(0)==128 && fading.restoredLayers==1,
              "mid-fade draws gear and cached action keys inside one half-opacity layer");
        SystemClock.now=2180;Canvas hidden=draw(c);
        check(hidden.texts.isEmpty() && hidden.circles==0 && hidden.bitmaps==0 && hidden.lines==0,
              "fully hidden layer includes mode pill gear action keys and joystick");
        one(c,0,8,800,400);
        check(alpha(c,50000)==1,"a held finger does not time out even without motion events");
        check((Integer)get(c,"lookPointer")==8,"first wake touch immediately keeps normal camera input");
        touch(c,5,1,new int[]{8,9},new float[]{800,1000},new float[]{400,400});
        touch(c,6,1,new int[]{8,9},new float[]{800,1000},new float[]{400,400});
        check(alpha(c,50000)==1,"releasing one of two fingers does not start idle hide");
        SystemClock.now=50000;one(c,1,8,800,400);
        check(alpha(c,51999)==1 && alpha(c,52180)==0,"countdown starts when the final finger is lifted");
        SystemClock.now=53000;one(c,0,2,800,400);one(c,3,2,800,400);
        check(alpha(c,55180)==0,"touch cancellation does not leave a permanently held pointer");
        set(c,"panelOpen",true);check(alpha(c,90000)==1,"settings remain visible while configuring");set(c,"panelOpen",false);
        set(c,"editing",true);check(alpha(c,90000)==1,"layout editor remains visible while configuring");set(c,"editing",false);
        set(c,"padConnected",true);set(c,"hideWithPad",true);SystemClock.now=90000;
        check(draw(c).circles==0,"controller mode also hides the launcher gear after touchscreen idle");
        c.onInputDeviceChanged(99);c.onInputDeviceAdded(100);c.onInputDeviceRemoved(100);
        check(alpha(c,90000)==0,"gamepad device activity does not reset touchscreen idle");
        c.updateEngineMode(EngineUiMode.GAME,90000);c.updateEngineMode(EngineUiMode.GAME,90050);
        check(alpha(c,90050)==0,"automatic game/menu recognition does not wake controls");
        c.onSystemBack();c.releaseInputs();check(alpha(c,90050)==0,"controller system Back does not count as a screen touch");
        one(c,0,3,800,400);check(alpha(c,99999)==1 && draw(c).bitmaps==1,"touching in controller mode wakes the cached launcher gear only");
        c.onWindowFocusChanged(false);check(alpha(c,99999)==0,"focus loss clears the held touch without resetting idle");c.onWindowFocusChanged(true);
        for(int seconds=0;seconds<=5;seconds++){
            SystemClock.now=0;Context saved=new Context();saved.getSharedPreferences("controls",0).edit().putInt("ui_auto_hide_seconds",seconds).apply();
            TouchControls v=controls(saved);
            check(alpha(v,seconds*1000L)==1,"timeout setting "+seconds+" starts fully visible");
            check(alpha(v,seconds*1000L+180)==(seconds==0?1:0),"timeout setting "+seconds+" has correct disabled/end behavior");
        }
        System.out.println("PASS: "+checks+" idle controls integration assertions");
    }
}

