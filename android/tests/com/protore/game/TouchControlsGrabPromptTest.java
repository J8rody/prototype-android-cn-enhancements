package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.libsdl.app.SDLActivity;

/** Overlay/input tests with injected signals; not evidence of actual mission detection. */
public final class TouchControlsGrabPromptTest {
    private static int checks;
    private static void check(boolean value,String message) {checks++;if(!value)throw new AssertionError(message);}
    private static Object get(Object owner,String name)throws Exception {
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    private static void set(Object owner,String name,Object value)throws Exception {
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);f.set(owner,value);
    }
    private static Object[] buttons(TouchControls c)throws Exception {return (Object[])get(c,"buttons");}
    private static boolean visible(TouchControls c,Object b)throws Exception {
        Method m=TouchControls.class.getDeclaredMethod("visible",b.getClass());m.setAccessible(true);return (Boolean)m.invoke(c,b);
    }
    private static float coord(Object b,String axis)throws Exception {return (Float)get(b,axis);}
    private static void touch(TouchControls c,int action,int id,float x,float y) {
        c.onTouchEvent(new MotionEvent(action,0,new int[]{id},new float[]{x},new float[]{y}));
    }
    private static void show(TouchControls c) {c.updateActionPrompt(1);c.updateActionPrompt(1);}
    private static TouchControls controls()throws Exception {
        SystemClock.now=0;TouchControls c=new TouchControls(new Context());set(c,"vibrate",false);SDLActivity.reset();return c;
    }
    private static void independentVisibility()throws Exception {
        TouchControls c=controls();Object[] bs=buttons(c);
        check(!visible(c,bs[4]),"menu initially hides grab");
        c.updateActionPrompt(1);check(!visible(c,bs[4]),"one sample cannot reveal grab");
        c.updateActionPrompt(1);check(visible(c,bs[4]),"confirmed hint reveals grab");
        check(!(Boolean)get(c,"gameMode"),"hint does not change menu mode");
        for(int i:new int[]{2,3,5,6,7})check(!visible(c,bs[i]),"other gameplay actions remain hidden");
        c.updateEngineMode(0,100);c.updateEngineMode(0,150);
        check(visible(c,bs[4])&&!(Boolean)get(c,"gameMode"),"cinematic mode does not override independent hint");
        c.updateActionPrompt(0);check(!visible(c,bs[4]),"clearing hint hides temporary grab");
        c.updateActionPrompt(1);c.updateActionPrompt(-1);c.updateActionPrompt(1);
        check(!visible(c,bs[4]),"unknown breaks confirmation");
        c.updateActionPrompt(1);check(visible(c,bs[4]),"fresh samples confirm");
        c.updateActionPrompt(99);check(!visible(c,bs[4]),"invalid sample removes override");
    }
    private static void keyAndMenuClick()throws Exception {
        TouchControls c=controls();Object grab=buttons(c)[4];show(c);
        float x=coord(grab,"cx"),y=coord(grab,"cy");
        touch(c,0,5,x,y);check(SDLActivity.keys.contains("down:"+KeyEvent.KEYCODE_E),"grab sends E down");
        touch(c,2,5,x+80,y+30);check(SDLActivity.mouse.isEmpty(),"cinematic grab drag never moves/clicks mouse");
        touch(c,1,5,x+80,y+30);check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_E),"finger up releases E outside button");
        SDLActivity.reset();touch(c,0,9,800,400);touch(c,2,9,820,410);touch(c,1,9,820,410);
        check(SDLActivity.keys.isEmpty(),"blank screen click does not send E");
        check(SDLActivity.mouse.size()>=3,"menu still receives mouse events");
        for(float[] event:SDLActivity.mouse)check(event[4]==0,"menu mouse stays absolute");
        touch(c,0,7,x,y);c.updateActionPrompt(0);
        check((Integer)get(grab,"pointer")==-1,"disappearing hint releases held pointer");
        check(((Map<?,?>)get(c,"pointerButton")).isEmpty(),"disappearing hint clears ownership");
        check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_E),"disappearing hint balances E up");
        int events=SDLActivity.mouse.size();touch(c,2,7,800,400);touch(c,1,7,800,400);
        check(SDLActivity.mouse.size()==events,"old grab finger cannot turn into a menu click");
    }
    private static void fadeAndSavedLayout()throws Exception {
        TouchControls c=controls();Object grab=buttons(c)[4];
        float x=coord(grab,"cx"),y=coord(grab,"cy");
        set(grab,"hidden",true);set(grab,"removed",true);set(grab,"opacityFactor",0f);
        ((TouchIdleFade)get(c,"idleFade")).setSeconds(1,0);show(c);SystemClock.now=10000;
        Canvas canvas=new Canvas();c.onDraw(canvas);
        check(canvas.bitmaps==1,"required grab stays drawn after other controls fade out");
        check(visible(c,grab),"required grab temporarily reveals hidden/deleted builtin");
        touch(c,0,1,x,y);check(SDLActivity.keys.contains("down:"+KeyEvent.KEYCODE_E),"faded overlay still accepts required grab");
        touch(c,1,1,x,y);c.updateActionPrompt(0);
        check((Boolean)get(grab,"hidden")&&(Boolean)get(grab,"removed")&&(Float)get(grab,"opacityFactor")==0f,
                "tutorial never modifies saved visibility/opacity");
        check(coord(grab,"cx")==x&&coord(grab,"cy")==y,"tutorial reuses saved position");
        check(!visible(c,grab),"saved deletion applies again after hint clears");
    }
    private static void lifecycleAndGameplay()throws Exception {
        TouchControls c=controls();Object grab=buttons(c)[4];show(c);
        set(c,"panelOpen",true);c.updateActionPrompt(1);
        check(!((Integer)get(c,"actionPrompt")!=0),"settings clear override");
        set(c,"panelOpen",false);check(!visible(c,grab),"closing settings never resurrects stale hint");
        show(c);c.onWindowFocusChanged(false);check(!((Integer)get(c,"actionPrompt")!=0),"focus loss clears hint");
        c.onWindowFocusChanged(true);check(!visible(c,grab),"focus regain needs fresh samples");
        show(c);c.onDetachedFromWindow();check(!((Integer)get(c,"actionPrompt")!=0),"detach clears hint");
        set(c,"hideWithPad",true);set(c,"padConnected",true);show(c);
        check(!visible(c,grab),"controller-only hiding is respected");set(c,"padConnected",false);
        c.updateEngineMode(1,100);c.updateEngineMode(1,150);
        check((Boolean)get(c,"gameMode")&&visible(c,buttons(c)[2]),"normal gameplay still restores original actions");
        SDLActivity.reset();float x=coord(grab,"cx"),y=coord(grab,"cy");
        touch(c,0,3,x,y);touch(c,2,3,x+20,y);touch(c,2,3,x+35,y+10);
        check(!SDLActivity.mouse.isEmpty(),"normal grab retains camera dragging");
        c.updateActionPrompt(0);check((Integer)get(grab,"pointer")==3,"hint clearing does not cancel ordinary gameplay hold");
        c.releaseInputs();check((Integer)get(grab,"pointer")==-1,"lifecycle release balances ordinary grab");
    }
    private static void specialTransition()throws Exception {
        TouchControls c=controls();Object grab=buttons(c)[4],special=buttons(c)[3];
        show(c);float gx=coord(grab,"cx"),gy=coord(grab,"cy");
        touch(c,0,2,gx,gy);
        c.updateActionPrompt(EngineGrabPrompt.SPECIAL);
        check(!visible(c,grab)&&!visible(c,special),"different prompt clears old control and waits for confirmation");
        check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_E),"grab-to-special immediately releases E");
        c.updateActionPrompt(EngineGrabPrompt.SPECIAL);
        check(visible(c,special)&&!visible(c,grab),"confirmed consume prompt reveals only special");
        check(!(Boolean)get(c,"gameMode"),"special prompt keeps cinematic/menu mode");
        check(!visible(c,buttons(c)[2])&&!visible(c,buttons(c)[5]),"attack/jump stay hidden during consume prompt");
        touch(c,2,2,coord(special,"cx"),coord(special,"cy"));touch(c,1,2,coord(special,"cx"),coord(special,"cy"));
        check(SDLActivity.mouse.isEmpty(),"old grab finger never rebinds to right mouse or menu");
        SDLActivity.reset();float x=coord(special,"cx"),y=coord(special,"cy");
        touch(c,0,3,x,y);
        check((Integer)get(c,"mouseState")==2,"special sends right mouse down");
        float[] down=SDLActivity.mouse.get(0);check(down[0]==2&&down[1]==0,"SDL receives right-button press");
        touch(c,2,3,x+50,y+20);check(SDLActivity.mouse.size()==1,"cinematic special drag does not move camera/mouse");
        c.updateActionPrompt(EngineGrabPrompt.GRAB);
        check((Integer)get(c,"mouseState")==0&&(Integer)get(special,"pointer")==-1,"special-to-grab clears held right mouse");
        check(SDLActivity.mouse.get(SDLActivity.mouse.size()-1)[1]==1,"right mouse release reaches SDL");
        c.updateActionPrompt(EngineGrabPrompt.GRAB);check(visible(c,grab)&&!visible(c,special),"returning prompt can reveal grab again");
        int events=SDLActivity.mouse.size();touch(c,1,3,x+50,y+20);
        check(SDLActivity.mouse.size()==events,"released special finger cannot emit a stray menu click");
        c.updateActionPrompt(EngineGrabPrompt.SPECIAL);c.updateActionPrompt(EngineGrabPrompt.GRAB);
        check(!visible(c,grab)&&!visible(c,special),"different prompt types cannot share a confirmation sample");
        c.updateActionPrompt(EngineGrabPrompt.SPECIAL);c.updateActionPrompt(EngineGrabPrompt.SPECIAL);
        touch(c,0,4,x,y);touch(c,1,4,x+80,y+40);
        check((Integer)get(c,"mouseState")==0,"ordinary special finger up releases right mouse outside button");
        c.updateActionPrompt(0);check(!visible(c,grab)&&!visible(c,special),"completed tutorial hides both temporary controls");
    }
    private static void specialMenuAndLifecycle()throws Exception {
        TouchControls c=controls();Object special=buttons(c)[3];
        c.updateActionPrompt(2);c.updateActionPrompt(2);
        float x=coord(special,"cx"),y=coord(special,"cy");
        touch(c,0,9,800,400);
        touch(c,2,9,820,400); // Commit a horizontal menu drag before adding the right-button finger.
        c.onTouchEvent(new MotionEvent(5,1,new int[]{9,4},new float[]{800,x},new float[]{400,y}));
        check((Integer)get(c,"mouseState")==3,"menu left click and required right button can coexist");
        c.updateActionPrompt(0);
        check((Integer)get(c,"mouseState")==1&&(Integer)get(c,"lookPointer")==9,"prompt removal preserves another finger's menu click");
        c.onTouchEvent(new MotionEvent(6,1,new int[]{9,4},new float[]{800,x},new float[]{400,y}));
        touch(c,1,9,800,400);check((Integer)get(c,"mouseState")==0,"menu click releases normally after special removal");
        set(special,"hidden",true);set(special,"removed",true);set(special,"opacityFactor",0f);
        ((TouchIdleFade)get(c,"idleFade")).setSeconds(1,0);
        c.updateActionPrompt(2);c.updateActionPrompt(2);SystemClock.now=10000;
        Canvas canvas=new Canvas();c.onDraw(canvas);check(canvas.bitmaps==1,"required special stays visible after global idle fade");
        touch(c,0,7,x,y);check((Integer)get(c,"mouseState")==2,"hidden/deleted special temporarily remains usable");
        c.onWindowFocusChanged(false);
        check((Integer)get(c,"mouseState")==0&&(Integer)get(c,"actionPrompt")==0,"focus loss clears special and releases right button");
        c.onWindowFocusChanged(true);
        check(!visible(c,special)&&(Boolean)get(special,"removed")&&(Boolean)get(special,"hidden"),"focus regain preserves original layout flags");
        c.updateActionPrompt(2);c.updateActionPrompt(2);touch(c,0,8,x,y);
        c.onTouchEvent(new MotionEvent(3,0,new int[]{8},new float[]{x},new float[]{y}));
        check((Integer)get(c,"mouseState")==0&&(Integer)get(special,"pointer")==-1,"system touch cancellation releases required special");
        c.updateActionPrompt(2);c.updateActionPrompt(2);touch(c,0,10,x,y);
        set(c,"panelOpen",true);c.releaseInputs();c.updateActionPrompt(2);
        check((Integer)get(c,"mouseState")==0&&(Integer)get(c,"actionPrompt")==0,"settings clear required special and input");
    }
    public static void main(String[] args)throws Exception {
        independentVisibility();keyAndMenuClick();fadeAndSavedLayout();lifecycleAndGameplay();
        specialTransition();specialMenuAndLifecycle();
        System.out.println("PASS: "+checks+" action-prompt overlay assertions (injected signals; special mission step not tested)");
    }
}
