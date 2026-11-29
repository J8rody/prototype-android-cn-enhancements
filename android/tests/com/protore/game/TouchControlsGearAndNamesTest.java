package com.protore.game;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.EditText;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.libsdl.app.SDLActivity;

/** Production editor actions; Android dialog and keyboard are recording boundaries. */
public final class TouchControlsGearAndNamesTest {
    static int checks;
    static final class Controls extends TouchControls {
        final int width,height;
        Controls(Context context,int width,int height){super(context);this.width=width;this.height=height;}
        @Override public int getWidth(){return width;}
        @Override public int getHeight(){return height;}
    }
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static Object get(Object owner,String name)throws Exception{
        Field f=(owner instanceof TouchControls?TouchControls.class:owner.getClass()).getDeclaredField(name);
        f.setAccessible(true);return f.get(owner);
    }
    static void set(Object owner,String name,Object value)throws Exception{
        Field f=(owner instanceof TouchControls?TouchControls.class:owner.getClass()).getDeclaredField(name);
        f.setAccessible(true);f.set(owner,value);
    }
    static Object call(Object owner,String name,Class<?>[] types,Object... args)throws Exception{
        Method m=(owner instanceof TouchControls?TouchControls.class:owner.getClass()).getDeclaredMethod(name,types);
        m.setAccessible(true);return m.invoke(owner,args);
    }
    static Controls create(Context context,int width,int height)throws Exception{
        Controls c=new Controls(context,width,height);
        call(c,"layoutButtons",new Class<?>[]{int.class,int.class},width,height);set(c,"vibrate",false);return c;
    }
    static void event(TouchControls c,int action,float x,float y){
        c.onTouchEvent(new MotionEvent(action,0,new int[]{7},new float[]{x},new float[]{y}));
    }
    static void draw(Controls c)throws Exception{call(c,"drawEditor",new Class<?>[]{Canvas.class},new Canvas());}
    static void tap(TouchControls c,String rect)throws Exception{
        RectF r=(RectF)get(c,rect);check(r.width()>0&&r.height()>0,rect+" visible");
        float x=r.centerX(),y=r.centerY();event(c,0,x,y);event(c,1,x,y);
    }
    static Object custom(Controls c)throws Exception{return ((Object[])get(c,"buttons"))[19];}
    static void rename(Controls c,Object button,String value)throws Exception{
        call(c,"renameCustomButton",new Class<?>[]{button.getClass(),String.class},button,value);
    }
    static void gear(int width,int height)throws Exception{
        Context context=new Context();Controls c=create(context,width,height);RectF r=(RectF)get(c,"gearRect");
        check(Math.abs(r.centerX()-(width-36))<.01&&r.centerY()==34&&r.width()==44,"old gear default preserved");
        Object gear=get(c,"settingsControl");call(c,"startEditing",new Class<?>[]{});set(c,"editorCollapsed",false);draw(c);
        SDLActivity.reset();event(c,0,r.centerX(),r.centerY());
        check(get(c,"selected")==gear,"touch selects gear");
        event(c,2,width*.72f,height*.52f);event(c,1,width*.72f,height*.52f);
        check(Math.abs(r.centerX()-width*.72f)<.1&&Math.abs(r.centerY()-height*.52f)<.1,"gear hit box follows drag");
        check(!(Boolean)get(c,"panelOpen")&&SDLActivity.keys.isEmpty()&&SDLActivity.mouse.isEmpty(),"drag sends no game input and does not open settings");
        draw(c);tap(c,"biggerRect");draw(c);
        check(Math.abs((Float)get(gear,"size")-1.1f)<.001&&Math.abs(r.width()-48.4f)<.01,"gear size and touch box scale together");
        check(((RectF)get(c,"visibilityRect")).width()==0&&((RectF)get(c,"deleteButtonRect")).width()==0,"gear has no hide/delete action");
        call(c,"deleteSelectedButton",new Class<?>[]{});check(get(c,"selected")==gear,"gear cannot be deleted");
        call(c,"saveLayoutSlot",new Class<?>[]{int.class},1);draw(c);tap(c,"doneRect");
        Controls restored=create(context,width,height);Object newGear=get(restored,"settingsControl");
        check(Math.abs((Float)get(newGear,"customX")-.72f)<.001&&(Float)get(newGear,"size")>1,"active gear layout persists");
        check(((Object[])get(restored,"buttons")).length==19,"gameplay indices unchanged");
        RectF moved=(RectF)get(restored,"gearRect");event(restored,0,moved.centerX(),moved.centerY());event(restored,1,moved.centerX(),moved.centerY());
        check((Boolean)get(restored,"panelOpen"),"moved gear opens settings");
        call(restored,"startEditing",new Class<?>[]{});set(restored,"editorCollapsed",false);call(restored,"resetLayout",new Class<?>[]{});
        check((Float)get(newGear,"customX")==-1&&(Float)get(newGear,"size")==1,"reset restores gear default");
        call(restored,"loadLayoutSlot",new Class<?>[]{int.class},1);
        check(Math.abs((Float)get(newGear,"customX")-.72f)<.001,"slot restores gear");
        set(restored,"selected",newGear);draw(restored);tap(restored,"biggerRect");draw(restored);tap(restored,"cancelEditRect");
        check(Math.abs((Float)get(newGear,"size")-1.1f)<.001,"cancel discards gear edit");
        call(restored,"startEditing",new Class<?>[]{});set(restored,"selected",((Object[])get(restored,"buttons"))[18]);
        call(restored,"cycleEditorSelection",new Class<?>[]{});check(get(restored,"selected")==newGear,"selection cycle reaches gear");
        call(restored,"cycleEditorSelection",new Class<?>[]{});check((Boolean)get(restored,"selectedStick"),"selection continues to joystick");
        set(newGear,"customX",0f);set(newGear,"customY",1f);set(newGear,"size",2f);
        call(restored,"layoutButtons",new Class<?>[]{int.class,int.class},width,height);
        RectF edge=(RectF)get(restored,"gearRect");check(edge.left>=0&&edge.bottom<=height,"resized gear stays on screen");
    }
    static void names(int width,int height,int mode)throws Exception{
        Context context=new Context();Controls c=create(context,width,height);
        call(c,"startEditing",new Class<?>[]{});set(c,"editorCollapsed",false);
        int[] codes={KeyEvent.KEYCODE_E,KeyEvent.KEYCODE_SPACE};
        call(c,"addCustomButton",new Class<?>[]{int.class,int[].class},mode,codes);
        Object button=get(c,"selected");String original=(String)get(button,"label");
        String encoding=(String)call(c,"serializeButtonDefinitions",new Class<?>[]{});
        draw(c);tap(c,"renameButtonRect");AlertDialog dialog=AlertDialog.last;
        check(dialog!=null&&dialog.showing&&dialog.title.equals("自定义按键名称"),"editor opens rename dialog");
        ((EditText)dialog.content).setText("抓取跳跃");dialog.clickPositive();
        check(get(button,"label").equals("抓取跳跃"),"dialog name updates label");
        check(call(c,"serializeButtonDefinitions",new Class<?>[]{}).equals(encoding),"rename preserves input and scope encoding");
        call(c,"saveLayout",new Class<?>[]{});call(c,"saveLayoutSlot",new Class<?>[]{int.class},0);
        Controls restored=create(context,width,height);Object loaded=custom(restored);
        check(get(loaded,"label").equals("抓取跳跃"),"name survives recreation");
        check(Arrays.equals((int[])get(loaded,mode==2?"chordKeys":"sequenceKeys"),codes),"codes remain identical");
        set(restored,"gameMode",true);SDLActivity.reset();
        float bx=(Float)get(loaded,"cx"),by=(Float)get(loaded,"cy");
        event(restored,0,bx,by);event(restored,1,bx,by);
        if(mode==2) check(SDLActivity.keys.equals(Arrays.asList("down:"+codes[0],"down:"+codes[1],"up:"+codes[1],"up:"+codes[0])),"renamed chord dispatches identical balanced input");
        else {
            check(SDLActivity.keys.equals(Arrays.asList("down:"+codes[0])),"renamed sequence starts original first key");
            restored.releaseInputs();check(SDLActivity.keys.equals(Arrays.asList("down:"+codes[0],"up:"+codes[0])),"renamed sequence releases safely");
        }
        rename(c,button,"临时名称");draw(c);tap(c,"cancelEditRect");
        check(get(custom(c),"label").equals("抓取跳跃"),"layout cancel discards rename");
        call(c,"startEditing",new Class<?>[]{});set(c,"selected",custom(c));set(c,"editorCollapsed",false);
        draw(c);tap(c,"renameButtonRect");dialog=AlertDialog.last;
        ((EditText)dialog.content).setText("取消此名");dialog.clickNegative();
        check(get(get(c,"selected"),"label").equals("抓取跳跃"),"dialog cancel preserves name");
        Object current=get(c,"selected");rename(c,current," "+(char)9+(char)10+" ");
        check(get(current,"label").equals(original),"empty name restores generated label");
        rename(c,current,"A|B:动作");call(c,"saveLayout",new Class<?>[]{});
        call(c,"loadLayoutSlot",new Class<?>[]{int.class},0);
        check(get(custom(c),"label").equals("抓取跳跃"),"slot has independent name");
        check(get(custom(create(context,width,height)),"label").equals("A|B:动作"),"separator characters do not damage schema");
        String longName=(String)call(c,"sanitizeCustomName",new Class<?>[]{String.class},"一二三四五六七八九十一二三四五");
        check(longName.codePointCount(0,longName.length())==12,"long name truncated by character");
        check(call(c,"sanitizeCustomName",new Class<?>[]{String.class},"a"+(char)10+"b"+(char)9+"c").equals("abc"),"control characters filtered");
        call(c,"startEditing",new Class<?>[]{});set(c,"selected",custom(c));call(c,"openButtonManager",new Class<?>[]{});
        set(c,"managerIgnoreNextUp",false);call(c,"drawButtonManager",new Class<?>[]{Canvas.class},new Canvas());tap(c,"managerRenameRect");
        check(AlertDialog.last.showing,"manager opens naming dialog");AlertDialog.last.clickNegative();
        context.getSharedPreferences("controls",0).edit().putString("custom_name_1","").apply();
        check(get(custom(create(context,width,height)),"label").equals(original),"old missing-name layout keeps generated label");
    }
    public static void main(String[] args)throws Exception{
        for(int[] s:new int[][]{{800,360},{1024,620}}){gear(s[0],s[1]);for(int mode:new int[]{2,3})names(s[0],s[1],mode);}
        System.out.println("PASS: "+checks+" gear editor and custom-name assertions; recording dialog boundary, no real IME");
    }
}
