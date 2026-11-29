package com.protore.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import org.libsdl.app.SDLActivity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Production view integration with recording Android/SDL doubles; device drawing/feel remains separate. */
public final class TouchControlsBatch2Test {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static Object get(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }
    private static Object call(Object object, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = object.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(object, args);
    }
    private static void call(Object object, String name) throws Exception { call(object, name, new Class<?>[0]); }
    private static Object button(TouchControls controls, String label) throws Exception {
        for (Object b : (Object[])get(controls, "buttons")) if (label.equals(get(b, "label"))) return b;
        throw new AssertionError(label);
    }
    private static float number(Object object, String name) throws Exception { return (Float)get(object, name); }
    private static void event(TouchControls c, int action, int index, int[] ids, float[] xs, float[] ys) {
        c.onTouchEvent(new MotionEvent(action, index, ids, xs, ys));
    }
    private static void single(TouchControls c, int action, int id, float x, float y) {
        event(c, action, 0, new int[]{id}, new float[]{x}, new float[]{y});
    }
    private static TouchControls controls(Context context) throws Exception {
        TouchControls c = new TouchControls(context);
        set(c, "gameMode", true);
        set(c, "vibrate", false);
        SDLActivity.reset();
        return c;
    }
    private static void tapRect(TouchControls c, String name) throws Exception {
        RectF rect = (RectF)get(c, name);
        float x = rect.centerX(), y = rect.centerY();
        single(c, 0, 90, x, y);
        single(c, 1, 90, x, y);
    }
    private static Canvas draw(TouchControls c, String method) throws Exception {
        Canvas canvas = new Canvas();
        call(c, method, new Class<?>[]{Canvas.class}, canvas);
        return canvas;
    }
    private static Object setting(TouchControls c, String key) throws Exception {
        return call(c, "setting", new Class<?>[]{String.class}, key);
    }

    private static void migrationAndCategories() throws Exception {
        Context context = new Context();
        context.getSharedPreferences("controls", 0).edit().putInt("ui_opacity", 0).putInt("ui_scale", 2)
                .putInt("ui_cam", 3).putInt("ui_invert", 1).putInt("ui_vibrate", 0)
                .putInt("ui_power_buttons", 1).putInt("ui_pad_hide", 1).putInt("ui_stick_run", 1)
                .putInt("ui_wheel_gain", 4).putInt("ui_drag_slop", 2)
                .putInt("ui_stick_mode", 1).putInt("ui_stick_deadzone", 1).putInt("ui_sprint_threshold", 0)
                .putInt("lsfg_multiplier", 2).putInt("lsfg_performance", 1).putInt("lsfg_flow", 3)
                .putFloat("pos2x", .63f).putFloat("pos2y", .72f).putFloat("size2", 1.4f).apply();
        TouchControls c = controls(context);
        check(number(c,"opacity") == .4f && number(c,"scale") == 1.2f, "legacy appearance values retained");
        check(number(c,"camGain") == 1.5f && (Boolean)get(c,"invertY"), "legacy camera/invert retained");
        check(!(Boolean)get(c,"vibrate") && (Boolean)get(c,"powerButtons") && (Boolean)get(c,"hideWithPad"),
                "legacy touch flags retained");
        check((Boolean)get(c,"autoRun") && (Boolean)get(c,"fixedStick"), "sprint state and stick mode restored");
        check(number(c,"wheelGain") == 2 && number(c,"buttonSlopDp") == 6, "wheel/slop indices retained");
        check(number(c,"stickDeadzone") == .2f && number(c,"sprintThreshold") == .8f, "new stick values restored");
        check(number(button(c,"攻击"),"customX") == .63f && number(button(c,"攻击"),"size") == 1.4f,
                "upgrade does not replace existing custom layout with preset");
        Set<String> seen = new HashSet<>();
        for (String page : new String[]{"settings", "touchSettings"}) {
            for (Object s : (Object[])get(c,page)) {
                String key = (String)get(s,"key");
                check(seen.add(key), "unique setting: " + key);
                check(!key.equals("ui_stick_run") && (!key.startsWith("ui_drag_") || key.equals("ui_drag_slop")),
                        "no redundant sprint/drag switch: " + key);
                check(page.equals("touchSettings") || (!key.equals("ui_cam") && !key.equals("ui_invert")
                        && !key.equals("ui_opacity") && !key.equals("ui_scale") && !key.equals("ui_pad_hide")
                        && !key.equals("ui_vibrate") && !key.equals("ui_power_buttons")), "touch setting classification");
            }
        }
        check((Integer)get(setting(c,"lsfg_multiplier"),"index") == 2
                && (Integer)get(setting(c,"lsfg_performance"),"index") == 1
                && (Integer)get(setting(c,"lsfg_flow"),"index") == 3, "LSFG settings stay mapped to original keys");
        check(draw(c,"drawPanel").texts.contains("作者：B站-风流倜傥你杰森；源代码：VinTeRuS"), "exact settings credit");
    }

    private static void edgeSprintAndMultiplePointers() throws Exception {
        Context context = new Context();TouchControls c = controls(context);
        Object toggle = button(c,"边缘冲刺"), sprint = button(c,"冲刺"), attack = button(c,"攻击");
        float tx = number(toggle,"cx"), ty = number(toggle,"cy");
        single(c,0,1,200,700);single(c,2,1,200,600);
        check(!(Boolean)get(c,"shiftDown"), "sprint mode defaults off");
        event(c,5,1,new int[]{1,2},new float[]{200,tx},new float[]{600,ty});
        event(c,6,1,new int[]{1,2},new float[]{200,tx},new float[]{600,ty});
        check((Boolean)get(c,"autoRun") && (Boolean)get(c,"stickRun"), "tap enables rim sprint while joystick held");
        check((Integer)get(c,"stickPointer") == 1, "toggle keeps joystick pointer");
        float sx = number(sprint,"cx"), sy = number(sprint,"cy"), ax = number(attack,"cx"), ay = number(attack,"cy");
        event(c,5,1,new int[]{1,3},new float[]{200,sx},new float[]{600,sy});
        event(c,5,2,new int[]{1,3,4},new float[]{200,sx,ax},new float[]{600,sy,ay});
        event(c,5,3,new int[]{1,3,4,5},new float[]{200,sx,ax,tx},new float[]{600,sy,ay,ty});
        event(c,6,3,new int[]{1,3,4,5},new float[]{200,sx,ax,tx},new float[]{600,sy,ay,ty});
        check(!(Boolean)get(c,"autoRun") && !(Boolean)get(c,"stickRun"), "disable immediately cancels joystick sprint");
        check((Boolean)get(c,"shiftDown") && (Boolean)get(c,"runButtonHeld"), "manual sprint retained when mode disabled");
        check((Integer)get(attack,"pointer") == 4 && (Integer)get(c,"mouseState") == 1, "toggle does not release attack");
        event(c,6,1,new int[]{1,3,4},new float[]{200,sx,ax},new float[]{600,sy,ay});
        check(!(Boolean)get(c,"shiftDown"), "releasing manual sprint after disable releases Shift");
        check(((boolean[])get(c,"dirDown"))[0], "movement kept during toggles");
        c.releaseInputs();SDLActivity.reset();
        single(c,0,8,tx,ty);single(c,2,8,tx+20,ty);single(c,1,8,tx,ty);
        check(!(Boolean)get(c,"autoRun"), "dragging toggle and returning does not toggle");
        single(c,0,8,tx,ty);single(c,3,8,tx,ty);
        check(!(Boolean)get(c,"autoRun"), "cancel does not toggle");
        single(c,0,8,tx,ty);single(c,1,8,tx+30,ty);
        check(!(Boolean)get(c,"autoRun"), "distant up without MOVE does not toggle");
        check(SDLActivity.keys.isEmpty() && SDLActivity.mouse.isEmpty(), "toggle sends no game key or camera motion");
        single(c,0,8,tx,ty);single(c,1,8,tx,ty);
        check((Boolean)get(new TouchControls(context),"autoRun"), "edge sprint state survives view recreation");
        c.releaseInputs();
        check(!(Boolean)get(c,"shiftDown") && ((Map<?,?>)get(c,"pointerButton")).isEmpty(), "cancel paths clear toggle pointers");
    }

    private static void joystickModesAndThresholds() throws Exception {
        TouchControls c = controls(new Context());set(c,"fixedStick",true);set(c,"autoRun",true);
        float hx = number(c,"stickHomeX"), hy = number(c,"stickHomeY"), r = number(c,"stickR");
        single(c,0,1,hx+150,hy);
        check((Integer)get(c,"stickPointer") == -1, "fixed stick cannot start outside its activation area");
        c.releaseInputs();single(c,0,1,hx+10,hy);
        check(number(c,"stickX") == hx && number(c,"stickY") == hy, "fixed stick stays at saved home");
        check(!((boolean[])get(c,"dirDown"))[3], "deadzone filters small displacement");
        single(c,2,1,hx+r*.31f,hy);
        check(((boolean[])get(c,"dirDown"))[3], "crossing configured deadzone presses direction");
        single(c,2,1,hx+r*.90f,hy);check(!(Boolean)get(c,"stickRun"), "95 percent rim threshold respected");
        single(c,2,1,hx+r*.96f,hy);check((Boolean)get(c,"stickRun"), "rim threshold starts sprint");
        single(c,2,1,hx+r*.86f,hy);check((Boolean)get(c,"stickRun"), "hysteresis avoids rim flicker");
        single(c,2,1,hx+r*.84f,hy);check(!(Boolean)get(c,"stickRun"), "retract releases stick sprint");
        single(c,1,1,hx,hy);check(SDLActivity.keys.contains("up:"+KeyEvent.KEYCODE_D), "stick release clears movement");
        set(c,"fixedStick",false);single(c,0,1,150,650);
        check(number(c,"stickX") == 150 && number(c,"stickY") == 650, "floating stick centres on initial touch");
        c.releaseInputs();
        check(number(c,"stickX") == hx && number(c,"stickY") == hy, "released floating stick returns home");
        set(c,"fixedStick",true);set(c,"autoRun",false);set(c,"sprintThreshold",1f);
        single(c,0,1,hx,hy);single(c,2,1,hx+r,hy-r);
        call(c,"setEdgeSprint",new Class<?>[]{boolean.class},true);
        check((Boolean)get(c,"stickRun"),"enabling at a diagonal rim uses raw touch position at 100 percent threshold");
        c.releaseInputs();
    }

    private static void hiddenJoystickRemainsUsable() throws Exception {
        for (boolean fixed : new boolean[]{false,true}) {
            Context context=new Context();TouchControls c=controls(context);
            set(c,"fixedStick",fixed);set(c,"stickHidden",true);set(c,"autoRun",true);
            float x=fixed?number(c,"stickHomeX"):200, y=fixed?number(c,"stickHomeY"):700;
            float r=number(c,"stickR");
            single(c,0,11,x,y);
            check((Integer)get(c,"stickPointer")==11 && (Integer)get(c,"lookPointer")==-1,
                    "hidden stick captures movement finger in mode "+fixed);
            single(c,2,11,x,y-r*.5f);
            check(((boolean[])get(c,"dirDown"))[0] && !(Boolean)get(c,"stickRun"),
                    "hidden stick walks below sprint distance");
            single(c,2,11,x,y-r*1.1f);
            check((Boolean)get(c,"stickRun") && (Boolean)get(c,"shiftDown"),"hidden stick can sprint");
            Object attack=button(c,"攻击");float ax=number(attack,"cx"),ay=number(attack,"cy");
            event(c,5,1,new int[]{11,12},new float[]{x,ax},new float[]{y-r*1.1f,ay});
            event(c,2,0,new int[]{11,12},new float[]{x,ax+12},new float[]{y-r*1.1f,ay});
            event(c,2,0,new int[]{11,12},new float[]{x,ax+25},new float[]{y-r*1.1f,ay});
            check((Integer)get(attack,"pointer")==12 && (Integer)get(c,"stickPointer")==11,
                    "hidden movement and held attack keep separate ownership");
            check(SDLActivity.mouse.stream().anyMatch(m->m[1]==2 && m[4]==1),
                    "hidden stick allows simultaneous action camera drag");
            event(c,6,0,new int[]{11,12},new float[]{x,ax+25},new float[]{y,ay});
            check(!(Boolean)get(c,"shiftDown") && !((boolean[])get(c,"dirDown"))[0],
                    "hidden stick up releases movement and sprint");
            check((Integer)get(attack,"pointer")==12,"stick release keeps independently held attack");
            c.releaseInputs();single(c,0,11,x,y);single(c,2,11,x,y-r*1.1f);single(c,3,11,x,y);
            check((Integer)get(c,"stickPointer")==-1 && !(Boolean)get(c,"shiftDown"),
                    "hidden stick cancel clears input");
            single(c,0,11,x,y);single(c,2,11,x,y-r*1.1f);c.onWindowFocusChanged(false);
            check(!(Boolean)get(c,"shiftDown") && (Integer)get(c,"stickPointer")==-1,
                    "background releases invisible movement");
            call(c,"saveLayout");
            TouchControls restored=controls(context);
            check((Boolean)get(restored,"stickHidden"),"hidden appearance survives saved layout");
        }
        TouchControls c=controls(new Context());set(c,"autoRun",true);
        Canvas shown=draw(c,"onDraw");set(c,"stickHidden",true);Canvas hidden=draw(c,"onDraw");
        check(shown.bitmaps-hidden.bitmaps==2 && shown.circles-hidden.circles==1,
                "hidden stick draws neither base, knob, nor sprint trigger ring");
        set(c,"editing",true);
        check(draw(c,"drawStick").texts.contains("外观已隐藏 · 仍可操作"),"editor explains hidden input stays active");
        set(c,"editing",false);set(c,"fixedStick",true);
        single(c,0,1,number(c,"stickHomeX")+number(c,"stickR")*2,number(c,"stickHomeY"));
        check((Integer)get(c,"stickPointer")==-1,"hidden fixed stick keeps original initial hit region");
        c.releaseInputs();set(c,"hideWithPad",true);set(c,"padConnected",true);single(c,0,1,200,700);
        check((Integer)get(c,"stickPointer")==-1,"global controller hide policy still disables touch stick");
        c.releaseInputs();
    }

    private static void expandedSprintDistances() throws Exception {
        int[] legacy={80,90,95,100}, values={50,60,70,80,90,95,100,125,150,175,200};
        for(int i=0;i<legacy.length;i++) {
            Context context=new Context();SharedPreferences prefs=context.getSharedPreferences("controls",0);
            prefs.edit().putInt("ui_sprint_threshold",i).apply();TouchControls c=controls(context);
            check(number(c,"sprintThreshold")==legacy[i]/100f,"legacy threshold retains value "+legacy[i]);
            check(prefs.getInt("ui_sprint_threshold_v2",-1)==-1,"constructor does not rewrite old preferences");
        }
        check(number(controls(new Context()),"sprintThreshold")==.95f,"default remains 95 percent");
        for(int i=0;i<values.length;i++) {
            Context context=new Context();SharedPreferences prefs=context.getSharedPreferences("controls",0);
            prefs.edit().putInt("ui_sprint_threshold",0).putInt("ui_sprint_threshold_v2",i).apply();
            TouchControls c=controls(context);set(c,"fixedStick",true);set(c,"autoRun",true);
            float threshold=values[i]/100f,x=number(c,"stickHomeX"),y=number(c,"stickHomeY"),r=number(c,"stickR");
            check(number(c,"sprintThreshold")==threshold,"v2 threshold overrides legacy value "+values[i]);
            single(c,0,1,x,y);single(c,2,1,x+r*.65f,y);
            check((Boolean)get(c,"stickRun")== (values[i]<=60),"same finger distance distinguishes threshold "+values[i]);
            single(c,2,1,x,y);single(c,2,1,x+r*(threshold-.02f),y);
            check(!(Boolean)get(c,"stickRun"),"just below trigger does not sprint "+values[i]);
            single(c,2,1,x+r*(threshold+.02f),y);
            check((Boolean)get(c,"stickRun"),"raw travel triggers configured distance "+values[i]);
            check(number(c,"knobX")<=x+r+.01f,"knob stays inside base even with extended sprint distance");
            single(c,2,1,x+r*(threshold-.05f),y);
            check((Boolean)get(c,"stickRun"),"hysteresis keeps sprint near threshold "+values[i]);
            single(c,2,1,x+r*(threshold-.12f),y);
            check(!(Boolean)get(c,"stickRun"),"retraction releases sprint "+values[i]);
            Canvas circle=draw(c,"drawStick");
            check(circle.circleRadii.contains(r*threshold),"visible ring matches actual finger trigger radius "+values[i]);
            c.releaseInputs();
        }
        Context context=new Context();TouchControls c=controls(context);
        SettingsTestDriver.category(c,2);SettingsTestDriver.choose(c,"ui_sprint_threshold_v2",6);
        check(number(c,"sprintThreshold")==1f,"actual settings slider updates trigger distance");
        check(context.getSharedPreferences("controls",0).getInt("ui_sprint_threshold_v2",-1)==6,
                "new setting writes the same v2 key read at startup");
        check(number(controls(context),"sprintThreshold")==1f,"updated setting survives view recreation");
        set(c,"panelOpen",false);set(c,"fixedStick",true);set(c,"autoRun",true);
        set(c,"sprintThreshold",.5f);set(c,"stickDeadzone",.4f);
        float x=number(c,"stickHomeX"),y=number(c,"stickHomeY"),r=number(c,"stickR");
        single(c,0,1,x,y);single(c,2,1,x+r*.6f,y);single(c,2,1,x+r*.36f,y-r*.36f);
        check(!(Boolean)get(c,"stickRun") && !(Boolean)get(c,"shiftDown"),
                "diagonal inside directional deadzone does not retain sprint from low threshold");
        c.releaseInputs();
    }

    private static void layoutSlotsAndEditor() throws Exception {
        Context context = new Context();TouchControls c = controls(context);Object attack = button(c,"攻击");
        set(attack,"customX",.61f);set(attack,"customY",.73f);set(attack,"size",1.4f);
        set(attack,"opacityFactor",.4f);set(attack,"hitScale",1.5f);set(attack,"hidden",true);
        set(c,"stickCustomX",.17f);set(c,"stickCustomY",.81f);set(c,"stickSize",1.2f);
        set(c,"stickOpacity",.6f);set(c,"stickHitScale",1.25f);set(c,"stickHidden",true);
        call(c,"saveLayout");call(c,"saveLayoutSlot",new Class<?>[]{int.class},0);
        TouchControls restored = controls(context);Object restoredAttack = button(restored,"攻击");
        for(String field:new String[]{"customX","customY","size","opacityFactor","hitScale","hidden"})
            check(get(attack,field).equals(get(restoredAttack,field)), "button field restored: "+field);
        for(String field:new String[]{"stickCustomX","stickCustomY","stickSize","stickOpacity","stickHitScale","stickHidden"})
            check(get(c,field).equals(get(restored,field)), "stick field restored: "+field);
        set(attack,"customX",.77f);set(attack,"hidden",false);
        call(c,"saveLayoutSlot",new Class<?>[]{int.class},1);
        check(!(Boolean)call(c,"loadLayoutSlot",new Class<?>[]{int.class},2) && number(attack,"customX") == .77f,
                "empty slot refuses to replace current layout");
        check((Boolean)call(c,"loadLayoutSlot",new Class<?>[]{int.class},0), "saved slot loads");
        check(number(attack,"customX") == .61f && (Boolean)get(attack,"hidden"), "slot zero isolated");
        call(c,"loadLayoutSlot",new Class<?>[]{int.class},1);
        check(number(attack,"customX") == .77f && !(Boolean)get(attack,"hidden"), "slot one isolated");
        for(int preset=0;preset<3;preset++) {
            call(c,"applyLayoutPreset",new Class<?>[]{int.class},preset);
            Object[] buttons=(Object[])get(c,"buttons");
            for(int i=2;i<=7;i++) check(number(buttons[i],"customX")>=0 && number(buttons[i],"customY")>=0,
                    "preset "+preset+" explicitly positions action "+i);
            check(number(button(c,"边缘冲刺"),"customX") == .19f, "preset positions edge toggle");
        }
        call(c,"startEditing");set(c,"selected",attack);
        Canvas canvas=draw(c,"drawEditor");
        check(canvas.texts.contains("保存到槽") && canvas.texts.contains("应用预设"), "editor exposes explicit save/apply actions");
        tapRect(c,"opacityRect");check(number(attack,"opacityFactor") == .2f, "editor opacity button cycles");
        draw(c,"drawEditor");tapRect(c,"hitSizeRect");check(number(attack,"hitScale") == 1.25f, "editor touch radius cycles");
        draw(c,"drawEditor");tapRect(c,"visibilityRect");check((Boolean)get(attack,"hidden"), "editor can hide selected key");
        draw(c,"drawEditor");tapRect(c,"collapseRect");
        check((Boolean)get(c,"editorCollapsed"), "toolbox collapses to permit dragging covered controls");
        draw(c,"drawEditor");tapRect(c,"cancelEditRect");
        check(!(Boolean)get(c,"editing") && number(attack,"customX") == .61f && number(attack,"opacityFactor") == .4f,
                "cancel restores all saved active layout fields");
        check((Boolean)get(attack,"hidden"), "cancel restores visibility");
        call(c,"loadLayoutSlot",new Class<?>[]{int.class},1);call(c,"saveLayout");
        check(number(button(controls(context),"攻击"),"customX") == .77f, "loaded layout persists only after saving");
        call(c,"resetLayout");call(c,"saveLayout");
        TouchControls defaults=controls(context);
        check(number(button(defaults,"攻击"),"customX") == -1 && number(defaults,"stickCustomX") == -1,
                "reset clears previously customized positions rather than reviving stale preferences");
        check((Boolean)call(defaults,"loadLayoutSlot",new Class<?>[]{int.class},0), "reset preserves independent layout slots");
    }

    private static void overlapAndHiddenControls() throws Exception {
        TouchControls c=controls(new Context());Object attack=button(c,"攻击"),jump=button(c,"跳跃");
        set(attack,"cx",1000f);set(attack,"cy",600f);set(attack,"hitScale",1.5f);
        set(jump,"cx",1030f);set(jump,"cy",600f);
        single(c,0,1,1030,600);
        check((Integer)get(jump,"pointer") == 1 && (Integer)get(attack,"pointer") == -1,
                "overlap selects nearest normalized button centre, not array order");
        c.releaseInputs();set(attack,"hidden",true);SDLActivity.reset();single(c,0,1,960,600);
        check((Integer)get(attack,"pointer") == -1 && (Integer)get(c,"mouseState") == 0, "hidden action cannot receive hits");
        c.releaseInputs();set(attack,"hidden",false);set(attack,"cx",1000f);set(attack,"cy",400f);
        single(c,0,1,1060,400);
        check((Integer)get(attack,"pointer") == 1, "expanded hit radius accepts beyond original circle");
        c.releaseInputs();set(c,"stickHidden",true);single(c,0,1,200,700);
        check((Integer)get(c,"stickPointer") == 1, "hidden stick keeps its touch activation area");c.releaseInputs();
        call(c,"startEditing");set(c,"editorCollapsed",true);draw(c,"drawEditor");set(attack,"hidden",true);
        single(c,0,1,1000,400);single(c,2,1,1100,500);single(c,1,1,1100,500);
        check(get(c,"selected") == attack && number(attack,"customX") == 1100f/1600,
                "hidden controls remain selectable and draggable in editor");
        Context damaged=new Context();damaged.getSharedPreferences("controls",0).edit()
                .putFloat("size2",Float.NaN).putFloat("pos2x",Float.POSITIVE_INFINITY).putFloat("hit2",100)
                .putFloat("alpha2",-1).apply();
        Object valid=button(controls(damaged),"攻击");
        check(number(valid,"size") == 1 && number(valid,"customX") == -1, "non-finite layout values recover safely");
        check(number(valid,"hitScale") == 1.5f && number(valid,"opacityFactor") == .2f, "layout values remain within supported ranges");
    }

    private static void everyButtonLayoutRoundtrip() throws Exception {
        Context context=new Context();TouchControls c=controls(context);
        Object[] before=(Object[])get(c,"buttons");
        String[] originalOrder={"确认","返回","攻击","特技","抓取","跳跃","锁定","冲刺","能力",
                "毁灭菜单","攻击技","防御","感知","毁灭技","记忆网","伪装","默瑟","边缘冲刺","恢复视角"};
        check(before.length==originalOrder.length,"no legacy control removed or renumbered");
        for(int i=0;i<before.length;i++) {
            check(originalOrder[i].equals(get(before[i],"label")),"stable layout index "+i);
            set(before[i],"customX",(i+1)/20f);set(before[i],"customY",(i+1)/25f);
            set(before[i],"size",.6f+.1f*(i%10));set(before[i],"opacityFactor",.2f+.2f*(i%5));
            set(before[i],"hitScale",.75f+.25f*(i%4));set(before[i],"hidden",i%2==0);
        }
        call(c,"saveLayout");
        Object[] after=(Object[])get(controls(context),"buttons");
        for(int i=0;i<before.length;i++)
            for(String field:new String[]{"customX","customY","size","opacityFactor","hitScale","hidden"})
                check(get(before[i],field).equals(get(after[i],field)),"layout roundtrip "+i+"/"+field);
    }

    public static void main(String[] args) throws Exception {
        migrationAndCategories();edgeSprintAndMultiplePointers();joystickModesAndThresholds();
        layoutSlotsAndEditor();overlapAndHiddenControls();everyButtonLayoutRoundtrip();
        hiddenJoystickRemainsUsable();expandedSprintDistances();
        System.out.println("PASS: "+checks+" batch 2 assertions (migration, sprint ownership, joystick, slots, editor, hit areas)");
    }
}
