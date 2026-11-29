package com.protore.game;

import android.content.Context;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import org.libsdl.app.SDLActivity;
import java.lang.reflect.Field;
import java.util.Map;

/** Feeds confirmed engine states through the production input view, independent of the native signal audit. */
public final class TouchControlsAutoModeTest {
    private static int checks;
    private static void check(boolean ok,String message) { checks++;if(!ok)throw new AssertionError(message); }
    private static Object get(Object object,String name)throws Exception {
        Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);
    }
    private static void set(Object object,String name,Object value)throws Exception {
        Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);
    }
    private static Object button(TouchControls c,String label)throws Exception {
        for(Object b:(Object[])get(c,"buttons")) if(label.equals(get(b,"label")))return b;
        throw new AssertionError(label);
    }
    private static float x(Object b)throws Exception{return (Float)get(b,"cx");}
    private static float y(Object b)throws Exception{return (Float)get(b,"cy");}
    private static void single(TouchControls c,int action,int id,float x,float y) {
        c.onTouchEvent(new MotionEvent(action,0,new int[]{id},new float[]{x},new float[]{y}));
    }
    private static void pointer(TouchControls c,int action,int index,int[] ids,float[] xs,float[] ys) {
        c.onTouchEvent(new MotionEvent(action,index,ids,xs,ys));
    }
    private static TouchControls controls()throws Exception {
        TouchControls c=new TouchControls(new Context());set(c,"vibrate",false);
        c.updateEngineMode(EngineUiMode.GAME,0);c.updateEngineMode(EngineUiMode.GAME,50);
        check((Boolean)get(c,"gameMode"),"initial confirmed game state switches automatically");
        SDLActivity.reset();return c;
    }
    private static void confirmed(TouchControls c,int mode,long time) {
        c.updateEngineMode(mode,time);c.updateEngineMode(mode,time+50);
    }
    private static void arbitration() {
        AutoTouchMode mode=new AutoTouchMode();
        check(mode.update(0,0,false)==-1,"first sample waits");
        check(mode.update(1,50,false)==-1,"different sample resets confirmation");
        check(mode.update(-1,100,false)==-1,"unknown never guesses");
        check(mode.update(1,150,false)==-1,"unknown resets candidate");
        check(mode.update(1,200,false)==1,"two game samples confirm");
        mode.manualOverride();
        check(mode.update(1,250,false)==-1,"manual override survives same native state");
        check(mode.update(0,300,false)==-1,"manual override waits for confirmed native edge");
        check(mode.update(0,350,false)==0,"next confirmed edge restores automatic mode");
        check(mode.update(1,400,true)==-1,"wheel/settings block automatic switch");
        check(mode.update(1,450,false)==-1 && mode.update(1,500,false)==1,"exit blocking rebases confirmation");
        mode.wheelReleased(600);
        check(mode.update(0,650,false)==-1 && mode.update(0,700,false)==-1,"wheel close cooldown");
        check(mode.update(1,750,false)==-1 && mode.update(1,800,false)==1,"wheel release returns to gameplay");
        check(mode.update(3,900,false)==-1,"invalid signal leaves mode unchanged");
        AutoTouchMode hint=new AutoTouchMode();
        check(hint.update(EngineUiMode.MENU,0,false)==-1 && hint.update(EngineUiMode.MENU,50,false)==0,
                "cinematic state first confirms menu mode");
        check(hint.update(EngineUiMode.ACTION_PROMPT,100,false)==-1
                && hint.update(EngineUiMode.ACTION_PROMPT,150,false)==-1,
                "brief button hints do not interrupt a cinematic");
        check(hint.update(EngineUiMode.ACTION_PROMPT,200,false)==1,
                "persistent actionable prompt restores gameplay after three samples");
        check(hint.update(EngineUiMode.MENU,250,false)==-1 && hint.update(EngineUiMode.MENU,300,false)==0,
                "clearing the prompt restores cinematic menu mode");
    }
    private static void startupUsesMenuUntilEngineConfirmsGameplay()throws Exception {
        TouchControls c=new TouchControls(new Context());
        check(!(Boolean)get(c,"gameMode"),"startup logo and loading begin with menu controls");
        c.updateEngineMode(EngineUiMode.UNKNOWN,0);
        check(!(Boolean)get(c,"gameMode"),"unknown/loading engine state keeps action buttons hidden");
        confirmed(c,EngineUiMode.MENU,100);
        check(!(Boolean)get(c,"gameMode"),"frontend logo remains in menu mode");
        confirmed(c,EngineUiMode.GAME,200);
        check((Boolean)get(c,"gameMode"),"game controls appear only after confirmed gameplay state");
    }
    private static void actionableButtonPromptRestoresAllControls()throws Exception {
        TouchControls c=controls();
        confirmed(c,EngineUiMode.MENU,100);
        check(!(Boolean)get(c,"gameMode"),"letterboxed scene without a prompt keeps controls hidden");
        c.updateEngineMode(EngineUiMode.ACTION_PROMPT,200);
        c.updateEngineMode(EngineUiMode.ACTION_PROMPT,250);
        check(!(Boolean)get(c,"gameMode"),"prompt needs consecutive confirmation before changing mode");
        c.updateEngineMode(EngineUiMode.ACTION_PROMPT,300);
        check((Boolean)get(c,"gameMode"),"persistent button hint restores the complete game control set");
        Object grab=button(c,"抓取");
        single(c,0,14,x(grab),y(grab));
        check(SDLActivity.keys.contains("down:"+KeyEvent.KEYCODE_E),"restored grab control sends its original E input");
        single(c,1,14,x(grab),y(grab));
        confirmed(c,EngineUiMode.MENU,350);
        check(!(Boolean)get(c,"gameMode"),"dismissing the button prompt returns to cinematic menu mode");
    }
    private static void heldGameInputAndMenuClick()throws Exception {
        TouchControls c=controls();Object sprint=button(c,"冲刺"),attack=button(c,"攻击"),target=button(c,"锁定");
        single(c,0,1,x(sprint),y(sprint));
        pointer(c,5,1,new int[]{1,2},new float[]{x(sprint),x(attack)},new float[]{y(sprint),y(attack)});
        pointer(c,5,2,new int[]{1,2,3},new float[]{x(sprint),x(attack),x(target)},new float[]{y(sprint),y(attack),y(target)});
        confirmed(c,0,100);
        check(!(Boolean)get(c,"gameMode"),"popup changes to menu");
        check(!(Boolean)get(c,"shiftDown") && (Integer)get(c,"mouseState")==0,"mode change releases sprint and attack");
        check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_TAB),"mode change releases lock");
        check(((Map<?,?>)get(c,"pointerButton")).isEmpty(),"no stale action fingers");
        int events=SDLActivity.mouse.size();single(c,1,2,1100,400);
        check(SDLActivity.mouse.size()==events,"old gameplay finger up does not click popup");
        single(c,0,8,1100,400);
        check((Integer)get(c,"mouseState")==0,"pending menu tap does not click before its gesture is known");
        single(c,2,8,1120,400);
        float[] down=SDLActivity.mouse.get(SDLActivity.mouse.size()-2);
        check(down[1]==0 && down[2]==1100 && down[3]==400 && down[4]==0,"continue receives absolute touch click");
        confirmed(c,1,200);
        float[] up=SDLActivity.mouse.get(SDLActivity.mouse.size()-1);
        check(up[1]==1 && up[4]==0,"resume releases menu mouse using old absolute mode");
        check((Boolean)get(c,"gameMode") && (Integer)get(c,"mouseState")==0,"gameplay restored with no carried attack");
        events=SDLActivity.mouse.size();single(c,1,8,1100,400);
        check(SDLActivity.mouse.size()==events,"old menu finger cannot become an attack on resume");
        single(c,0,9,x(attack),y(attack));single(c,2,9,x(attack)+10,y(attack));
        single(c,2,9,x(attack)+12,y(attack)+2);
        float[] motion=SDLActivity.mouse.get(SDLActivity.mouse.size()-1);
        check(motion[1]==2 && motion[4]==1 && motion[0]==1,"action drag works after automatic return");
        c.releaseInputs();
    }
    private static void manualWheelAndOverlays()throws Exception {
        TouchControls c=controls();RectF mode=(RectF)get(c,"modeRect");
        single(c,0,7,mode.centerX(),mode.centerY());single(c,1,7,mode.centerX(),mode.centerY());
        confirmed(c,1,100);check(!(Boolean)get(c,"gameMode"),"manual menu choice is not overwritten each poll");
        confirmed(c,0,200);confirmed(c,1,300);
        check((Boolean)get(c,"gameMode"),"native menu/game edge re-enables automatic switching");
        Object wheel=button(c,"能力");single(c,0,1,x(wheel),y(wheel));
        confirmed(c,0,400);
        check((Boolean)get(c,"gameMode") && (Integer)get(wheel,"pointer")==1,"wheel selection has priority over paused flag");
        SystemClock.now=500;single(c,1,1,x(wheel),y(wheel));
        confirmed(c,0,550);check((Boolean)get(c,"gameMode"),"wheel close transient ignored");
        confirmed(c,1,700);confirmed(c,0,800);
        check(!(Boolean)get(c,"gameMode"),"real popup switches after wheel cooldown");
        set(c,"panelOpen",true);confirmed(c,1,900);
        check(!(Boolean)get(c,"gameMode"),"settings prevents background mode changes");
        set(c,"panelOpen",false);confirmed(c,1,1000);
        check((Boolean)get(c,"gameMode"),"mode catches up after closing settings");
        set(c,"editing",true);confirmed(c,0,1100);
        check((Boolean)get(c,"gameMode"),"layout editor not interrupted by native state");
        set(c,"editing",false);c.onWindowFocusChanged(false);confirmed(c,0,1200);
        check((Boolean)get(c,"gameMode"),"focus loss suspends mode changes");
        c.onWindowFocusChanged(true);confirmed(c,0,1300);
        check(!(Boolean)get(c,"gameMode"),"focus regain resumes automatic mode");
        confirmed(c,-1,1400);check(!(Boolean)get(c,"gameMode"),"unavailable signal retains current mode");
        c.onAttachedToWindow();check((Boolean)get(c,"modePolling"),"attach enables observer");
        ((Runnable)get(c,"modePoll")).run();check((Boolean)get(c,"modeReaderUnavailable"),"missing JNI falls back without crash");
        c.onDetachedFromWindow();check(!(Boolean)get(c,"modePolling"),"detach stops observer");
    }
    public static void main(String[] args)throws Exception {
        arbitration();startupUsesMenuUntilEngineConfirmsGameplay();actionableButtonPromptRestoresAllControls();
        heldGameInputAndMenuClick();manualWheelAndOverlays();
        System.out.println("PASS: "+checks+" automatic touch-mode assertions (release, absolute click, return, manual, wheel, lifecycle)");
    }
}
