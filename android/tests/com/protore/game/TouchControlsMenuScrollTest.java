package com.protore.game;

import android.content.Context;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.libsdl.app.SDLActivity;

/** Production touch path and SDL recording doubles; real menu rendering still needs device acceptance. */
public final class TouchControlsMenuScrollTest {
    private static int checks;
    private static void check(boolean value,String text){checks++;if(!value)throw new AssertionError(text);}
    private static Object get(Object o,String n)throws Exception {
        Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);
    }
    private static void set(Object o,String n,Object v)throws Exception {
        Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);
    }
    private static TouchControls controls()throws Exception {
        TouchControls c=new TouchControls(new Context());set(c,"vibrate",false);
        ((RectF)get(c,"gearRect")).setEmpty();((RectF)get(c,"modeRect")).setEmpty();
        SDLActivity.reset();return c;
    }
    private static void touch(TouchControls c,int action,int id,float x,float y){
        c.onTouchEvent(new MotionEvent(action,0,new int[]{id},new float[]{x},new float[]{y}));
    }
    private static List<float[]> events(int action){
        List<float[]> out=new ArrayList<>();for(float[] e:SDLActivity.mouse)if(e[1]==action)out.add(e);return out;
    }
    private static float wheel(){float y=0;for(float[] e:events(8))y+=e[3];return y;}
    private static void mode(TouchControls c,int mode,long now){c.updateEngineMode(mode,now);c.updateEngineMode(mode,now+50);}
    private static void vertical()throws Exception {
        TouchControls c=controls();touch(c,0,1,800,500);touch(c,2,1,800,400);
        check(wheel()<0,"upward menu swipe must emit negative SDL wheel instead of only moving the mouse");
        check(events(0).isEmpty(),"scroll gesture must not press the menu item at its start");
        check(events(2).size()==1,"scroll keeps cursor at the original target");
        float before=wheel();touch(c,1,1,800,400);
        check(wheel()==before&&events(0).isEmpty()&&events(1).isEmpty(),"scroll release never adds a click or extra wheel");
        SDLActivity.reset();touch(c,0,2,800,400);touch(c,2,2,802,510);touch(c,1,2,802,510);
        check(wheel()>0,"downward menu swipe emits positive wheel");
        for(float[] e:events(8))check(e[2]==0&&e[4]==0,"wheel uses the vertical axis, independent of camera-relative mode");
        check((Integer)get(c,"mouseState")==0,"scroll has no held mouse buttons");
    }
    private static void tapAndDrag()throws Exception {
        TouchControls c=controls();touch(c,0,1,800,400);touch(c,2,1,803,403);
        check(events(0).isEmpty()&&events(8).isEmpty(),"small jitter stays undecided and never clicks early");
        touch(c,1,1,803,403);
        check(events(0).size()==1&&events(1).size()==1,"tap sends one left down/up pair on release");
        float[] down=events(0).get(0),up=events(1).get(0);
        check(down[0]==1&&up[0]==0&&down[2]==803&&down[3]==403&&up[2]==803&&up[3]==403,
                "tap keeps matching absolute click coordinates and balanced states");
        check(down[4]==0&&up[4]==0&&SDLActivity.keys.isEmpty(),"tap remains a mouse click, not keyboard input");
        SDLActivity.reset();touch(c,0,2,800,400);touch(c,2,2,850,403);
        check(events(0).size()==1&&(Integer)get(c,"mouseState")==1,"horizontal drag holds the left mouse button");
        check(events(0).get(0)[2]==800&&events(0).get(0)[3]==400,"drag begins at the original slider position");
        touch(c,2,2,855,550);touch(c,1,2,855,550);
        check(events(8).isEmpty()&&events(1).size()==1,"committed horizontal drag cannot turn into scrolling");
        check((Integer)get(c,"mouseState")==0,"horizontal drag releases left mouse");
    }
    private static void accumulation()throws Exception {
        TouchControls c=controls();touch(c,0,1,800,500);
        for(int y=498;y>=400;y-=2)touch(c,2,1,800,y);
        float slow=wheel();check(slow<0,"small incremental moves accumulate wheel notches");
        touch(c,1,1,800,400);SDLActivity.reset();touch(c,0,2,800,500);touch(c,2,2,800,400);
        check(wheel()==slow,"wheel distance is independent of event frequency");
        touch(c,2,2,800,400);check(wheel()==slow,"stationary finger does not repeat wheel events");
        touch(c,2,2,900,450);check(events(0).isEmpty(),"scroll direction lock prevents an accidental drag");
        touch(c,1,2,900,450);SDLActivity.reset();
        touch(c,0,3,800,400);touch(c,1,3,800,400);
        check(events(8).isEmpty()&&events(0).size()==1,"new gesture starts with no residual wheel or scrolling state");
    }
    private static void cancellation()throws Exception {
        for(int path=0;path<5;path++){
            TouchControls c=controls();touch(c,0,5,800,400);
            if(path==0)touch(c,3,5,800,400);
            else if(path==1)c.onWindowFocusChanged(false);
            else if(path==2)c.releaseInputs();
            else if(path==3)mode(c,1,100);
            else c.onDetachedFromWindow();
            int before=SDLActivity.mouse.size();touch(c,1,5,800,400);
            check(events(0).isEmpty()&&events(1).isEmpty(),"cancelled pending menu tap never becomes a click, path="+path);
            check(SDLActivity.mouse.size()==before,"old finger up is ignored after cancellation, path="+path);
            check((Integer)get(c,"mouseState")==0,"cancel path leaves no held mouse state");
        }
        TouchControls c=controls();touch(c,0,1,800,400);touch(c,2,1,850,400);
        mode(c,1,100);float[] up=events(1).get(0);
        check(up[4]==0&&(Integer)get(c,"mouseState")==0,"mode transition releases real menu drag in old absolute coordinates");
    }
    private static void otherInputs()throws Exception {
        TouchControls c=controls();set(c,"gameMode",true);touch(c,0,1,800,400);touch(c,2,1,800,300);touch(c,1,1,800,300);
        check(events(8).isEmpty(),"normal gameplay vertical swipe never becomes a menu wheel");
        check(!events(2).isEmpty()&&events(2).get(0)[4]==1,"normal gameplay still uses relative camera input");
        c=controls();c.updateActionPrompt(2);c.updateActionPrompt(2);
        Object special=((Object[])get(c,"buttons"))[3];float x=(Float)get(special,"cx"),y=(Float)get(special,"cy");
        touch(c,0,4,x,y);
        c.onTouchEvent(new MotionEvent(5,1,new int[]{4,7},new float[]{x,800},new float[]{y,500}));
        c.onTouchEvent(new MotionEvent(2,0,new int[]{4,7},new float[]{x,800},new float[]{y,400}));
        check(wheel()<0&&(Integer)get(c,"mouseState")==2,"menu wheel preserves independent special/right-mouse hold");
        c.onTouchEvent(new MotionEvent(6,1,new int[]{4,7},new float[]{x,800},new float[]{y,400}));
        check((Integer)get(c,"mouseState")==2,"scroll finger release does not release special");
        touch(c,1,4,x,y);check((Integer)get(c,"mouseState")==0,"special releases normally after concurrent scrolling");
    }
    private static void returnLabel()throws Exception {
        TouchControls c=controls();Object back=((Object[])get(c,"buttons"))[1];
        check("返回".equals(get(back,"label"))&&(Integer)get(back,"keycode")==KeyEvent.KEYCODE_ESCAPE,
                "renamed builtin retains Esc and original layout index");
        float x=(Float)get(back,"cx"),y=(Float)get(back,"cy");touch(c,0,1,x,y);touch(c,1,1,x,y);
        check(SDLActivity.keys.contains("down:"+KeyEvent.KEYCODE_ESCAPE)&&SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_ESCAPE),
                "return control still sends balanced Esc");
    }
    public static void main(String[] args)throws Exception {
        vertical();tapAndDrag();accumulation();cancellation();otherInputs();returnLabel();
        System.out.println("PASS: "+checks+" menu tap/scroll/drag/return assertions (SDL recording doubles; device menu pending)");
    }
}
