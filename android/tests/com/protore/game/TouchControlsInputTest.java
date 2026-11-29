package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import org.libsdl.app.SDLActivity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Executes the production view/input code with recording Android/SDL doubles; not a device/rendering test. */
public final class TouchControlsInputTest {
    private static int checks;
    private static void check(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    private static Object get(Object object,String name)throws Exception{
        Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);
    }
    private static void set(Object object,String name,Object value)throws Exception{
        Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);
    }
    private static Object button(TouchControls c,String label)throws Exception{
        for(Object b:(Object[])get(c,"buttons")) if(label.equals(get(b,"label")))return b;
        throw new AssertionError(label);
    }
    private static void event(TouchControls c,int action,int index,int[] ids,float[] xs,float[] ys){
        c.onTouchEvent(new MotionEvent(action,index,ids,xs,ys));
    }
    private static void single(TouchControls c,int action,int id,float x,float y){
        event(c,action,0,new int[]{id},new float[]{x},new float[]{y});
    }
    private static List<float[]> movements(){
        List<float[]> out=new ArrayList<>();
        for(float[] m:SDLActivity.mouse)if(m[1]==2)out.add(m);
        return out;
    }
    private static void relative(float x,float y,String message){
        List<float[]> list=movements();float[] m=list.get(list.size()-1);
        check(m[2]==x&&m[3]==y&&m[4]==1,message);
    }
    private static TouchControls controls()throws Exception{
        TouchControls c=new TouchControls(new Context());
        set(c,"gameMode",true);set(c,"vibrate",false);
        ((RectF)get(c,"modeRect")).setEmpty();((RectF)get(c,"gearRect")).setEmpty();
        SDLActivity.reset();return c;
    }
    private static float x(Object b)throws Exception{return (Float)get(b,"cx");}
    private static float y(Object b)throws Exception{return (Float)get(b,"cy");}
    private static void call(Object object,String name)throws Exception{
        Method m=object.getClass().getDeclaredMethod(name);m.setAccessible(true);m.invoke(object);
    }
    private static void actionButtons()throws Exception{
        for(String label:new String[]{"冲刺","锁定","攻击","特技","抓取","跳跃"}){
            TouchControls c=controls();Object b=button(c,label);float x=x(b),y=y(b);
            single(c,0,5,x,y);
            check((Integer)get(b,"pointer")==5,label+" pointer captured");
            int keysBefore=SDLActivity.keys.size(),mouseBefore=SDLActivity.mouse.size();
            check(keysBefore+mouseBefore==1,label+" action presses immediately");
            single(c,2,5,x+3,y+4);check(movements().isEmpty(),label+" jitter filtered");
            single(c,2,5,x+10,y);check(movements().isEmpty(),label+" no jump on threshold crossing");
            single(c,2,5,x+12,y+2);relative(3,3,label+" same-finger motion while held");
            check(SDLActivity.keys.size()==keysBefore,label+" no repeated key press while sliding");
            if((Integer)get(b,"mouseButton")!=0){
                float[] m=movements().get(0);check((int)m[0]==(Integer)get(b,"mouseButton"),label+" mouse held during motion");
            }
            Object adjacent=button(c,label.equals("跳跃")?"攻击":"跳跃");
            single(c,2,5,x(adjacent),y(adjacent));
            check((Integer)get(adjacent,"pointer")==-1,label+" crossing another button does not trigger it");
            single(c,1,5,x(adjacent),y(adjacent));
            check((Integer)get(b,"pointer")==-1,label+" releases outside original button");
            check(((Map<?,?>)get(c,"pointerButton")).isEmpty(),label+" binding cleared");
            check(!(Boolean)get(c,"shiftDown")&&(Integer)get(c,"mouseState")==0,label+" no key/mouse state left held");
        }
    }
    private static void alwaysOnAndVisuals()throws Exception{
        String[] labels={"冲刺","锁定","攻击","特技","抓取","跳跃"};
        String[] keys={"sprint","target","attack","special","grab","jump"};
        for(int i=0;i<labels.length;i++){
            String label=labels[i];Context context=new Context();
            context.getSharedPreferences("controls",0).edit().putInt("ui_drag_"+keys[i],0).apply();
            TouchControls c=new TouchControls(context);set(c,"gameMode",true);set(c,"vibrate",false);
            SDLActivity.reset();Object b=button(c,label);
            check((Boolean)get(b,"cameraDrag"),label+" supports camera by default");
            single(c,0,5,x(b),y(b));
            single(c,2,5,x(b)+30,y(b)+10);single(c,2,5,x(b)+32,y(b)+12);
            relative(3,3,label+" old disabled preference cannot turn camera off");
            int before=movements().size();
            event(c,5,1,new int[]{5,8},new float[]{x(b)+60,x(b)},new float[]{y(b)+20,y(b)});
            event(c,2,0,new int[]{5,8},new float[]{x(b)+32,x(b)+80},new float[]{y(b)+12,y(b)+80});
            check(movements().size()==before,label+" second finger on held button is not a blank look");
            c.releaseInputs();
            set(b,"pointer",5);
            Canvas canvas=new Canvas();
            Method draw=c.getClass().getDeclaredMethod("drawButton",Canvas.class,b.getClass());draw.setAccessible(true);draw.invoke(c,canvas,b);
            check(canvas.lines==0&&!canvas.circleRadii.contains(10f),label+" draws no wheel tether/ring");
        }
        for(String label:new String[]{"能力","毁灭菜单"}){
            TouchControls c=controls();Object b=button(c,label);set(b,"pointer",5);
            Canvas canvas=new Canvas();Method draw=c.getClass().getDeclaredMethod("drawButton",Canvas.class,b.getClass());
            draw.setAccessible(true);draw.invoke(c,canvas,b);
            check(canvas.lines==1&&canvas.circleRadii.contains(10f),label+" retains original tether/ring");
        }
    }
    private static void multiTouchAndWheel()throws Exception{
        TouchControls c=controls();Object attack=button(c,"攻击"),jump=button(c,"跳跃");
        float ax=x(attack),ay=y(attack),jx=x(jump),jy=y(jump);
        single(c,0,5,ax,ay);
        event(c,5,1,new int[]{5,8},new float[]{ax,jx},new float[]{ay,jy});
        event(c,2,0,new int[]{5,8},new float[]{ax+10,jx+20},new float[]{ay,jy});
        event(c,2,0,new int[]{8,5},new float[]{jx+40,ax+12},new float[]{jy,ay+2});
        check(movements().size()==1,"only one motion per move packet despite two dragging action fingers");
        relative(3,3,"first effective owner controls camera independent of pointer order");
        event(c,6,0,new int[]{5,8},new float[]{ax+12,jx+40},new float[]{ay+2,jy});
        single(c,2,8,jx+300,jy);check(movements().size()==1,"handoff rebased");
        single(c,2,8,jx+307,jy);single(c,2,8,jx+309,jy+2);relative(3,3,"other held action can take over");
        Object wheel=button(c,"能力");float wx=x(wheel),wy=y(wheel);
        event(c,5,1,new int[]{8,9},new float[]{jx+309,wx},new float[]{jy+2,wy});
        set(c,"camGain",2f);set(c,"wheelGain",1f);set(c,"invertY",true);
        event(c,2,0,new int[]{8,9},new float[]{jx+400,wx+4},new float[]{jy+100,wy+2});
        relative(10,5,"wheel gain independent of camera gain and invert-Y");
        event(c,6,1,new int[]{8,9},new float[]{jx+400,wx+4},new float[]{jy+100,wy+2});
        int before=movements().size();single(c,2,8,jx+500,jy+500);
        check(movements().size()==before,"wheel exit rebases action camera");
        c.releaseInputs();
    }
    private static int mouseTransitions(){
        int count=0;for(float[] m:SDLActivity.mouse)if(m[1]!=2)count++;return count;
    }
    private static void blankPriorityWithThreeFingers()throws Exception{
        for(String label:new String[]{"冲刺","锁定","攻击","特技","抓取","跳跃","自定义组合"}){
            TouchControls c=controls();Object b;
            if(label.equals("自定义组合")){
                Method add=c.getClass().getDeclaredMethod("addCustomButton",int.class,int[].class);add.setAccessible(true);
                add.invoke(c,2,new int[]{TouchKeyCatalog.MOUSE_LEFT,TouchKeyCatalog.MOUSE_RIGHT,KeyEvent.KEYCODE_SPACE});
                b=get(c,"selected");
            }else b=button(c,label);
            float ax=x(b),ay=y(b);
            single(c,0,1,200,700);single(c,2,1,200,600);
            event(c,5,1,new int[]{1,5},new float[]{200,ax},new float[]{600,ay});
            event(c,2,0,new int[]{1,5},new float[]{200,ax+10},new float[]{600,ay});
            event(c,2,0,new int[]{1,5},new float[]{200,ax+12},new float[]{600,ay+2});
            relative(3,3,label+" action moves camera while joystick is held");
            int keyCount=SDLActivity.keys.size(),transitions=mouseTransitions();
            event(c,5,2,new int[]{1,5,9},new float[]{200,ax+12,800},new float[]{600,ay+2,400});
            int motionCount=movements().size();
            event(c,2,0,new int[]{1,5,9},new float[]{200,ax+100,800},new float[]{600,ay+100,400});
            check(movements().size()==motionCount,label+" blank touch blocks action before moving");
            event(c,2,0,new int[]{9,5,1},new float[]{804,ax+120,200},new float[]{402,ay+120,600});
            relative(6,3,label+" third finger takes over without summing action displacement");
            event(c,2,0,new int[]{5,1,9},new float[]{ax+140,200,804},new float[]{ay+140,600,402});
            check(movements().size()==motionCount+1,label+" stationary blank owner continues to block action");
            check((Integer)get(b,"pointer")==5 && (Integer)get(c,"stickPointer")==1,
                    label+" action and joystick keep their original fingers");
            check(SDLActivity.keys.size()==keyCount && mouseTransitions()==transitions,
                    label+" takeover neither releases nor retriggers held inputs");
            if((Integer)get(c,"mouseState")!=0){
                float[] m=movements().get(movements().size()-1);
                check((int)m[0]==(Integer)get(c,"mouseState"),label+" mouse buttons stay held during third-finger motion");
            }
            event(c,6,2,new int[]{1,5,9},new float[]{200,ax+140,804},new float[]{600,ay+140,402});
            event(c,2,0,new int[]{1,5},new float[]{200,ax+200},new float[]{600,ay+200});
            event(c,2,0,new int[]{1,5},new float[]{200,ax+203},new float[]{600,ay+204});
            event(c,2,0,new int[]{1,5},new float[]{200,ax+206},new float[]{600,ay+200});
            check(movements().size()==motionCount+1,label+" handback drops suppressed motion and reapplies slop");
            event(c,2,0,new int[]{1,5},new float[]{200,ax+208},new float[]{600,ay+202});
            relative(3,3,label+" action smoothly resumes camera control");
            check(SDLActivity.keys.size()==keyCount && mouseTransitions()==transitions,label+" handback preserves held inputs");
            single(c,3,1,200,600);
            check(((Map<?,?>)get(c,"pointerButton")).isEmpty() && (Integer)get(c,"lookPointer")==-1
                    && (Integer)get(c,"stickPointer")==-1 && (Integer)get(c,"mouseState")==0,
                    label+" cancel releases all three-finger state");
        }
    }
    private static void blankFingerRetainsRole()throws Exception{
        TouchControls c=controls();Object attack=button(c,"攻击"),jump=button(c,"跳跃");
        single(c,0,9,800,400);
        single(c,2,9,x(jump),y(jump));
        check((Integer)get(jump,"pointer")==-1,"blank finger crossing jump never presses jump");
        single(c,1,9,x(jump),y(jump));
        single(c,0,5,x(attack),y(attack));
        single(c,2,5,800,400);single(c,2,5,802,402);
        check((Integer)get(c,"lookPointer")==-1 && (Integer)get(attack,"pointer")==5,
                "action finger entering blank space keeps action role");
        c.onWindowFocusChanged(false);
        check((Integer)get(attack,"pointer")==-1 && (Integer)get(c,"mouseState")==0,
                "focus loss clears original action binding");
    }
    private static void releasePaths()throws Exception{
        for(int path=0;path<4;path++){
            TouchControls c=controls();Object sprint=button(c,"冲刺"),attack=button(c,"攻击"),target=button(c,"锁定");
            single(c,0,1,x(sprint),y(sprint));
            event(c,5,1,new int[]{1,2},new float[]{x(sprint),x(attack)},new float[]{y(sprint),y(attack)});
            event(c,5,2,new int[]{1,2,3},new float[]{x(sprint),x(attack),x(target)},new float[]{y(sprint),y(attack),y(target)});
            if(path==0)single(c,3,1,x(sprint),y(sprint));
            if(path==1)c.onWindowFocusChanged(false);
            if(path==2)c.onDetachedFromWindow();
            if(path==3){
                ((RectF)get(c,"gearRect")).set(1500,10,1550,60);
                event(c,5,3,new int[]{1,2,3,4},new float[]{x(sprint),x(attack),x(target),1520},new float[]{y(sprint),y(attack),y(target),30});
                event(c,6,3,new int[]{1,2,3,4},new float[]{x(sprint),x(attack),x(target),1520},new float[]{y(sprint),y(attack),y(target),30});
                check((Boolean)get(c,"panelOpen"),"settings opens after releasing gameplay input");
            }
            check(!(Boolean)get(c,"shiftDown")&&(Integer)get(c,"mouseState")==0,"release path "+path+" clears Shift and mouse");
            check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_TAB),"release path "+path+" releases Tab");
            check(((Map<?,?>)get(c,"pointerButton")).isEmpty(),"release path "+path+" removes all held bindings");
        }
        TouchControls c=controls();set(c,"autoRun",true);
        single(c,0,1,200,700);single(c,2,1,200,600);
        check((Boolean)get(c,"stickRun"),"joystick rim starts sprint");
        Object sprint=button(c,"冲刺");
        event(c,5,1,new int[]{1,2},new float[]{200,x(sprint)},new float[]{600,y(sprint)});
        event(c,6,1,new int[]{1,2},new float[]{200,x(sprint)},new float[]{600,y(sprint)});
        check((Boolean)get(c,"shiftDown"),"releasing sprint button preserves joystick sprint");
        c.releaseInputs();check(!(Boolean)get(c,"shiftDown"),"all-input release clears shared Shift");
    }
    private static void settingsAndPersistence()throws Exception{
        Context context=new Context();TouchControls c=new TouchControls(context);
        SettingsTestDriver.category(c,2);Canvas canvas=new Canvas();
        Method draw=c.getClass().getDeclaredMethod("drawPanel",Canvas.class);draw.setAccessible(true);draw.invoke(c,canvas);
        check(canvas.texts.contains("视角与摇杆")&&canvas.texts.contains("震动与按键"),"approved touch sections drawn");
        check(canvas.texts.stream().anyMatch(s->s.startsWith("轮盘选择速度")),"independent wheel sensitivity displayed");
        check(canvas.texts.stream().noneMatch(s->s.contains("键滑动镜头")),"per-key switches removed");
        check((Float)get(c,"buttonSlopDp")==5f,"default deadzone is 5dp");
        SettingsTestDriver.choose(c,"ui_cam",3);
        check((Float)get(c,"camGain")==1.5f,"camera speed setting applies without restart");
        TouchControls next=new TouchControls(context);
        check((Float)get(next,"camGain")==1.5f,"camera setting restored on next launch");
        check((Boolean)get(button(next,"跳跃"),"cameraDrag"),"action drags always enabled");
        SettingsTestDriver.category(c,1);Canvas general=new Canvas();draw.invoke(c,general);
        check(general.texts.stream().anyMatch(s->s.startsWith("Lossless.dll")),"general LSFG settings retained");
    }
    public static void main(String[] args)throws Exception{
        actionButtons();alwaysOnAndVisuals();multiTouchAndWheel();blankPriorityWithThreeFingers();
        blankFingerRetainsRole();releasePaths();settingsAndPersistence();
        System.out.println("PASS: "+checks+" production TouchControls assertions (six keys, held input, visuals, multi-touch, wheel priority, lifecycle, settings persistence)");
    }
}
