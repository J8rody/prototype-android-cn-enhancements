package com.protore.game;

import android.content.Context;
import android.view.KeyEvent;
import org.libsdl.app.SDLActivity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Runs production touch input using the same recording SDL doubles as the other input tests. */
public final class TouchControlsSystemBackTest {
    private static int checks;
    private static void check(boolean ok,String message) {checks++;if(!ok)throw new AssertionError(message);}
    private static Object get(Object object,String name)throws Exception {
        Field f=TouchControls.class.getDeclaredField(name);f.setAccessible(true);return f.get(object);
    }
    private static void set(Object object,String name,Object value)throws Exception {
        Field f=TouchControls.class.getDeclaredField(name);f.setAccessible(true);f.set(object,value);
    }
    private static void call(Object object,String name)throws Exception {
        Method m=TouchControls.class.getDeclaredMethod(name);m.setAccessible(true);m.invoke(object);
    }
    public static void main(String[] args)throws Exception {
        TouchControls c=new TouchControls(new Context());
        SDLActivity.reset();
        try {call(c,"onSystemBack");}
        catch(NoSuchMethodException missing) {throw new AssertionError("system back has no production Esc input path",missing);}
        check(SDLActivity.keys.size()==1 && SDLActivity.keys.get(0).equals("down:"+KeyEvent.KEYCODE_ESCAPE),
              "committed system back presses the same Esc as the menu button");
        check((Boolean)get(c,"systemBackEscapeDown"),"Esc stays down until its scheduled release");
        Runnable release=(Runnable)get(c,"systemBackRelease");
        call(c,"onSystemBack");
        check(SDLActivity.keys.size()==1,"a duplicate callback during one pulse does not issue a second Esc");
        release.run();
        check(SDLActivity.keys.size()==2 && SDLActivity.keys.get(1).equals("up:"+KeyEvent.KEYCODE_ESCAPE),
              "scheduled release sends Esc up");
        check(!(Boolean)get(c,"systemBackEscapeDown"),"scheduled release clears the held state");
        release.run();check(SDLActivity.keys.size()==2,"late duplicate release is harmless");
        call(c,"onSystemBack");c.releaseInputs();
        check(SDLActivity.keys.size()==4 && SDLActivity.keys.get(3).equals("up:"+KeyEvent.KEYCODE_ESCAPE),
              "input cancellation releases a pending system-back Esc");
        release.run();check(SDLActivity.keys.size()==4,"cancelled timer cannot release another input");
        call(c,"onSystemBack");c.onWindowFocusChanged(false);
        check(SDLActivity.keys.size()==6 && !(Boolean)get(c,"systemBackEscapeDown"),"losing focus releases Esc");
        call(c,"onSystemBack");check(SDLActivity.keys.size()==6,"background callbacks do not inject Esc");
        c.onWindowFocusChanged(true);
        set(c,"panelOpen",true);call(c,"onSystemBack");
        check(!(Boolean)get(c,"panelOpen") && SDLActivity.keys.size()==6,"back closes touch settings without game Esc");
        set(c,"editing",true);call(c,"onSystemBack");
        check(!(Boolean)get(c,"editing") && SDLActivity.keys.size()==6,"back cancels layout editing without game Esc");
        set(c,"gameMode",true);call(c,"onSystemBack");release.run();
        check(SDLActivity.keys.size()==8,"game mode accepts another complete system-back pulse");
        set(c,"gameMode",false);call(c,"onSystemBack");release.run();
        check(SDLActivity.keys.size()==10,"menu mode uses the same Esc for back navigation");
        for(int i=0;i<20;i++){call(c,"onSystemBack");release.run();}
        check(SDLActivity.keys.size()==50 && !(Boolean)get(c,"systemBackEscapeDown"),"repeated back actions have balanced key pairs");
        System.out.println("PASS: "+checks+" system-back input assertions");
    }
}
