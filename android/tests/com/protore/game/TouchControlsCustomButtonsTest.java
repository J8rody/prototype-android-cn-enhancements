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

/** Drives the layout editor's actual add/delete UI and input dispatch with the recording SDL surface. */
public final class TouchControlsCustomButtonsTest {
    private static int checks;
    private static final class SizedControls extends TouchControls {
        final int width, height;
        SizedControls(int width,int height) { super(new Context());this.width=width;this.height=height; }
        @Override public int getWidth(){return width;}
        @Override public int getHeight(){return height;}
    }
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    private static Object get(Object object, String name) throws Exception {
        for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass()) {
            try { Field field=type.getDeclaredField(name);field.setAccessible(true);return field.get(object); }
            catch(NoSuchFieldException ignored) { /* continue to the owner class */ }
        }
        throw new NoSuchFieldException(name);
    }
    private static void set(Object object, String name, Object value) throws Exception {
        for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass()) {
            try { Field field=type.getDeclaredField(name);field.setAccessible(true);field.set(object,value);return; }
            catch(NoSuchFieldException ignored) { /* continue to the owner class */ }
        }
        throw new NoSuchFieldException(name);
    }
    private static Object call(Object object, String name, Class<?>[] types, Object... args) throws Exception {
        for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass()) {
            try { Method method=type.getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(object,args); }
            catch(NoSuchMethodException ignored) { /* continue to the owner class */ }
        }
        throw new NoSuchMethodException(name);
    }
    private static Object button(TouchControls controls, String label) throws Exception {
        for (Object button : (Object[])get(controls,"buttons")) if (label.equals(get(button,"label"))) return button;
        throw new AssertionError(label);
    }
    private static void event(TouchControls controls, int action, float x, float y) {
        controls.onTouchEvent(new MotionEvent(action,0,new int[]{17},new float[]{x},new float[]{y}));
    }
    private static void tap(TouchControls controls, String rectName) throws Exception {
        RectF rect=(RectF)get(controls,rectName);float x=rect.centerX(),y=rect.centerY();
        event(controls,0,x,y);event(controls,1,x,y);
    }
    private static void drawManager(TouchControls controls) throws Exception {
        call(controls,"drawButtonManager",new Class<?>[]{Canvas.class},new Canvas());
    }
    private static void key(TouchControls controls, int code) throws Exception {
        for (TouchKeyCatalog.Key item : TouchKeyCatalog.inCategory(TouchKeyCatalog.LETTERS))
            if (item.code == code) { tapKey(controls,item);return; }
        for (int category=0;category<TouchKeyCatalog.categoryCount();category++)
            for (TouchKeyCatalog.Key item : TouchKeyCatalog.inCategory(category))
                if (item.code == code) { tapKey(controls,item);return; }
        throw new AssertionError("key missing from picker: " + code);
    }
    private static void tapKey(TouchControls controls, TouchKeyCatalog.Key key) throws Exception {
        TouchKeyCatalog.Key[] page = TouchKeyCatalog.inCategory((Integer)get(controls,"managerCategory"));
        int pageIndex=-1;for(int i=0;i<page.length;i++)if(page[i].code==key.code)pageIndex=i;
        if(pageIndex<0) {
            int category=key.category;
            set(controls,"managerCategory",category);set(controls,"managerPage",0);
            drawManager(controls);page=TouchKeyCatalog.inCategory(category);
            for(int i=0;i<page.length;i++)if(page[i].code==key.code)pageIndex=i;
        }
        int pageNo=pageIndex/12;
        set(controls,"managerPage",pageNo);drawManager(controls);
        RectF rect=((RectF[])get(controls,"managerKeyRects"))[pageIndex%12];
        float x=rect.centerX(),y=rect.centerY();
        event(controls,0,x,y);event(controls,1,x,y);
    }

    private static void openPicker(TouchControls controls) throws Exception {
        call(controls,"drawCompactEditorPanel",new Class<?>[]{Canvas.class},new Canvas());
        tap(controls,"manageButtonsRect"); // the up event that opened the page is ignored by the manager
        drawManager(controls);
        tap(controls,"managerAddRect");
        drawManager(controls);
    }

    private static void addChord(Context context) throws Exception {
        TouchControls controls=new TouchControls(context);set(controls,"gameMode",true);set(controls,"vibrate",false);
        call(controls,"startEditing",new Class<?>[]{});SDLActivity.reset();openPicker(controls);
        key(controls,TouchKeyCatalog.MOUSE_LEFT);key(controls,TouchKeyCatalog.MOUSE_RIGHT);
        check(((ArrayList<?>)get(controls,"customKeyCodes")).size()==2,"picker records the chord selection");
        drawManager(controls);tap(controls,"managerCommitRect");
        String label="左键+右键";
        Object custom=button(controls,label);
        check((Integer)get(custom,"inputMode")==2,"chord mode is stored on the created control");
        set(controls,"gameMode",true);set(controls,"editing",false);
        float x=(Float)get(custom,"cx"),y=(Float)get(custom,"cy");
        event(controls,0,x,y);
        check(SDLActivity.mouse.size()==2 && SDLActivity.mouse.get(0)[0]==1
                && SDLActivity.mouse.get(0)[1]==0,
                "custom chord presses the left mouse button");
        check(SDLActivity.mouse.get(1)[0]==3 && SDLActivity.mouse.get(1)[1]==0,
                "custom chord presses the right mouse button while left remains held");
        event(controls,1,x,y);
        check(SDLActivity.mouse.size()==4 && SDLActivity.mouse.get(2)[0]==1
                && SDLActivity.mouse.get(2)[1]==1
                && SDLActivity.mouse.get(3)[0]==0 && SDLActivity.mouse.get(3)[1]==1,
                "mouse chord releases buttons in reverse order");
        call(controls,"saveLayout",new Class<?>[]{});call(controls,"saveLayoutSlot",new Class<?>[]{int.class},0);

        set(controls,"selected",custom);call(controls,"deleteSelectedButton",new Class<?>[]{});
        check(customButtonCount(controls)==0,"deleting a custom control removes it from the live layout");
        check((Boolean)call(controls,"loadLayoutSlot",new Class<?>[]{int.class},0),"saved layout slot reloads custom definition");
        check(button(controls,label)!=null,"layout slot round-trips the mouse/keyboard chord definition");
        TouchControls restored=new TouchControls(context);
        check(button(restored,label)!=null,"active layout persists the custom chord across view recreation");
    }

    private static int customButtonCount(TouchControls controls) throws Exception {
        int count=0;for(Object b:(Object[])get(controls,"buttons"))if((Boolean)get(b,"custom"))count++;return count;
    }
    private static Object customByMode(TouchControls controls,int mode) throws Exception {
        for(Object b:(Object[])get(controls,"buttons"))if((Boolean)get(b,"custom")&&(Integer)get(b,"inputMode")==mode)return b;
        throw new AssertionError("custom input mode " + mode);
    }

    private static void customVisibilityAndCameraDrag(Context context) throws Exception {
        TouchControls controls=new TouchControls(context);set(controls,"gameMode",true);set(controls,"vibrate",false);
        call(controls,"startEditing",new Class<?>[]{});SDLActivity.reset();openPicker(controls);
        key(controls,KeyEvent.KEYCODE_E);tap(controls,"managerCommitRect");
        Object custom=customByMode(controls,2);
        check((Integer)get(custom,"displayMode")==TouchControls.DISPLAY_GAME,
                "new custom button defaults to gameplay visibility");
        set(controls,"editing",false);
        check((Boolean)call(controls,"visible",new Class<?>[]{custom.getClass()},custom),
                "game-scoped custom button is visible in gameplay");
        set(controls,"gameMode",false);
        check(!(Boolean)call(controls,"visible",new Class<?>[]{custom.getClass()},custom),
                "game-scoped custom button hides in menu mode");

        set(controls,"editing",true);set(controls,"selected",custom);set(controls,"gameMode",true);
        call(controls,"drawCompactEditorPanel",new Class<?>[]{Canvas.class},new Canvas());
        RectF editor=(RectF)get(controls,"editorBounds");
        RectF[] scope=(RectF[])get(controls,"displayModeRects");
        for(RectF rect:scope)check(rect.left>=editor.left&&rect.top>=editor.top&&rect.right<=editor.right
                &&rect.bottom<=editor.bottom,"visibility segment fits inside the compact editor");
        call(controls,"editorTap",new Class<?>[]{float.class,float.class},
                scope[TouchControls.DISPLAY_MENU].centerX(),scope[TouchControls.DISPLAY_MENU].centerY());
        check((Integer)get(custom,"displayMode")==TouchControls.DISPLAY_MENU,
                "menu segment selects menu-only visibility");
        set(controls,"editing",false);set(controls,"gameMode",false);
        check((Boolean)call(controls,"visible",new Class<?>[]{custom.getClass()},custom),
                "menu-scoped custom button appears in menu mode");
        set(controls,"gameMode",true);
        check(!(Boolean)call(controls,"visible",new Class<?>[]{custom.getClass()},custom),
                "menu-scoped custom button hides in gameplay");
        set(controls,"editing",true);
        call(controls,"editorTap",new Class<?>[]{float.class,float.class},
                scope[TouchControls.DISPLAY_ALWAYS].centerX(),scope[TouchControls.DISPLAY_ALWAYS].centerY());
        check((Integer)get(custom,"displayMode")==TouchControls.DISPLAY_ALWAYS,
                "always segment selects both-mode visibility");
        call(controls,"editorTap",new Class<?>[]{float.class,float.class},
                scope[TouchControls.DISPLAY_MENU].centerX(),scope[TouchControls.DISPLAY_MENU].centerY());
        check((Integer)get(custom,"displayMode")==TouchControls.DISPLAY_MENU,
                "visibility mode cycle can return to menu mode");
        call(controls,"saveLayout",new Class<?>[]{});call(controls,"saveLayoutSlot",new Class<?>[]{int.class},1);
        call(controls,"deleteSelectedButton",new Class<?>[]{});
        check((Boolean)call(controls,"loadLayoutSlot",new Class<?>[]{int.class},1),
                "saved slot restores its custom visibility setting");
        Object restoredSlot=customByMode(controls,2);
        check((Integer)get(restoredSlot,"displayMode")==TouchControls.DISPLAY_MENU,
                "custom visibility mode survives layout slot serialization");
        TouchControls restored=new TouchControls(context);
        call(restored,"layoutButtons",new Class<?>[]{int.class,int.class},800,360);
        check((Integer)get(customByMode(restored,2),"displayMode")==TouchControls.DISPLAY_MENU,
                "custom visibility mode persists across view recreation");

        Object restoredButton=customByMode(restored,2);
        set(restored,"editing",false);set(restored,"gameMode",true);set(restoredButton,"displayMode",TouchControls.DISPLAY_GAME);
        SDLActivity.reset();float x=(Float)get(restoredButton,"cx"),y=(Float)get(restoredButton,"cy");
        event(restored,0,x,y);event(restored,2,x+24,y+10);event(restored,2,x+34,y+20);
        event(restored,1,x+34,y+20);
        boolean dragged=false;
        for(float[] mouse:SDLActivity.mouse) if(mouse[1]==2&&mouse[4]==1) dragged=true;
        check(dragged,"holding a custom action while moving the finger routes camera motion");
        check(SDLActivity.keys.equals(java.util.Arrays.asList("down:"+KeyEvent.KEYCODE_E,
                "up:"+KeyEvent.KEYCODE_E)),"camera dragging preserves the held custom key down/up lifetime");

        Class<?> buttonClass=custom.getClass();
        java.lang.reflect.Constructor<?> constructor=buttonClass.getDeclaredConstructor(int.class,int.class,int[].class);
        constructor.setAccessible(true);
        Object powerWheel=constructor.newInstance(88,2,new int[]{KeyEvent.KEYCODE_R});
        Object powerMacro=constructor.newInstance(89,3,new int[]{KeyEvent.KEYCODE_R,KeyEvent.KEYCODE_W});
        check((Boolean)get(powerWheel,"wheel")&&!(Boolean)get(powerWheel,"cameraDrag"),
                "a custom single-key R wheel keeps selection motion priority");
        check(!(Boolean)get(powerMacro,"wheel")&&(Boolean)get(powerMacro,"cameraDrag"),
                "ordered macros keep camera drag without claiming wheel selection");
    }

    private static void legacyVisibilityMigration(Context context) throws Exception {
        TouchControls controls=new TouchControls(context);
        android.content.SharedPreferences preferences=(android.content.SharedPreferences)get(controls,"prefs");
        preferences.edit().putString("button_definitions","2|0|1|1:2:33").apply();
        call(controls,"readButtonDefinitions",new Class<?>[]{String.class},"");
        Object legacy=customByMode(controls,2);
        check((Integer)get(legacy,"displayMode")==TouchControls.DISPLAY_ALWAYS,
                "v0.39 custom buttons migrate without changing their always-visible behavior");
        check(((String)call(controls,"serializeButtonDefinitions",new Class<?>[]{})).startsWith("4|"),
                "saving migrated layouts writes the expanded-defaults schema");
    }

    private static void addSequenceAndRestoreBuiltin(Context context) throws Exception {
        TouchControls controls=new TouchControls(context);set(controls,"gameMode",true);set(controls,"vibrate",false);
        call(controls,"startEditing",new Class<?>[]{});SDLActivity.reset();openPicker(controls);
        tap(controls,"managerModeSequenceRect");drawManager(controls);
        key(controls,KeyEvent.KEYCODE_A);key(controls,KeyEvent.KEYCODE_W);
        tap(controls,"managerCommitRect");Object sequence=customByMode(controls,3);
        check((Integer)get(sequence,"inputMode")==3,"sequence mode creates a sequential macro control");
        set(controls,"editing",false);
        float x=(Float)get(sequence,"cx"),y=(Float)get(sequence,"cy");
        event(controls,0,x,y);event(controls,1,x,y);
        check(SDLActivity.keys.equals(java.util.Arrays.asList("down:"+KeyEvent.KEYCODE_A)),"sequence starts on touch");
        controls.onWindowFocusChanged(false);
        check(SDLActivity.keys.equals(java.util.Arrays.asList("down:"+KeyEvent.KEYCODE_A,"up:"+KeyEvent.KEYCODE_A)),
                "focus loss cancels the pending sequence and releases its key");

        Object grab=button(controls,"抓取");set(controls,"editing",true);set(controls,"selected",grab);
        call(controls,"drawCompactEditorPanel",new Class<?>[]{Canvas.class},new Canvas());
        RectF deleteRect=(RectF)get(controls,"deleteButtonRect");
        boolean handled=(Boolean)call(controls,"editorTap",new Class<?>[]{float.class,float.class},deleteRect.centerX(),deleteRect.centerY());
        check(handled && (Boolean)get(grab,"removed"),"deleting a built-in control marks it removed without shifting old indices: "+deleteRect.left+","+deleteRect.top+","+deleteRect.right+","+deleteRect.bottom);
        call(controls,"saveLayout",new Class<?>[]{});
        call(controls,"drawCompactEditorPanel",new Class<?>[]{Canvas.class},new Canvas());
        tap(controls,"manageButtonsRect"); // uses the editor's actual button-manager entry point
        drawManager(controls);RectF[] restore=(RectF[])get(controls,"managerRestoreRects");
        int first=restore[0].right<=restore[0].left?1:0;
        check(restore[first].right>restore[first].left,"manager displays the removed default control for restoration: count="+((Object[])get(controls,"managerRestoreButtons")).length+" rect="+restore[first].left+","+restore[first].top+","+restore[first].right+","+restore[first].bottom+" page="+get(controls,"managerPage"));
        float rx=restore[first].centerX(),ry=restore[first].centerY();event(controls,0,rx,ry);
        event(controls,1,rx,ry);
        check(!(Boolean)get(grab,"removed"),"tapping the removed key restores it");
    }

    private static void pickerFitsPhoneAndTablet() throws Exception {
        for(int[] size:new int[][]{{800,360},{1024,620}}) {
            SizedControls controls=new SizedControls(size[0],size[1]);
            call(controls,"layoutButtons",new Class<?>[]{int.class,int.class},size[0],size[1]);
            set(controls,"buttonManagerOpen",true);set(controls,"customKeyPickerOpen",true);
            call(controls,"drawButtonManager",new Class<?>[]{Canvas.class},new Canvas());
            RectF bounds=(RectF)get(controls,"managerBounds");
            check(bounds.left>=0&&bounds.top>=0&&bounds.right<=size[0]&&bounds.bottom<=size[1],
                    "key picker stays within " + size[0] + "x" + size[1] + " viewport");
            RectF[] keys=(RectF[])get(controls,"managerKeyRects");int visible=0;
            for(RectF rect:keys)if(rect.right>rect.left&&rect.bottom>rect.top){visible++;check(
                    rect.left>=bounds.left&&rect.top>=bounds.top&&rect.right<=bounds.right&&rect.bottom<=bounds.bottom,
                    "selectable key tile remains within manager panel");}
            check(visible>0,"key picker renders selectable key tiles");
            RectF pageControl=(RectF)get(controls,"managerPageNextRect");
            check(pageControl.right<=pageControl.left,
                    "single-page default key categories do not show a useless next-page control");
        }
    }

    private static void managerPagingOnlyShowsUsefulAction() throws Exception {
        SizedControls controls=new SizedControls(800,360);
        set(controls,"editing",true);
        set(controls,"buttonManagerOpen",true);
        call(controls,"refreshRestoreButtons",new Class<?>[]{});
        drawManager(controls);
        RectF emptyPageControl=(RectF)get(controls,"managerPageNextRect");
        check(emptyPageControl.right<=emptyPageControl.left,
                "restore manager hides pagination when there is no second page");
        Object[] buttons=(Object[])get(controls,"buttons");
        for(int i=0;i<13;i++)set(buttons[i],"removed",true);
        call(controls,"refreshRestoreButtons",new Class<?>[]{});
        drawManager(controls);
        RectF next=(RectF)get(controls,"managerPageNextRect");
        check(next.right>next.left,"restore manager shows pagination when more than one page exists");
        tap(controls,"managerPageNextRect");
        check((Integer)get(controls,"managerPage")==1,"next page reaches remaining restore controls");
        drawManager(controls);
        tap(controls,"managerPageNextRect");
        check((Integer)get(controls,"managerPage")==0,"last restore page cycles back without a dead previous-page button");
    }

    private static void editorActionsFitCompactAndTablet() throws Exception {
        for(int[] size:new int[][]{{800,360},{1024,620}}) {
            SizedControls controls=new SizedControls(size[0],size[1]);
            call(controls,"layoutButtons",new Class<?>[]{int.class,int.class},size[0],size[1]);
            call(controls,"startEditing",new Class<?>[]{});set(controls,"editorCollapsed",false);
            set(controls,"selected",button(controls,"抓取"));
            call(controls,"drawEditor",new Class<?>[]{Canvas.class},new Canvas());
            RectF panel=(RectF)get(controls,"editorBounds");
            for(String name:new String[]{"manageButtonsRect","deleteButtonRect","opacityRect","visibilityRect","hitSizeRect"}) {
                RectF rect=(RectF)get(controls,name);
                check(rect.left>=panel.left && rect.top>=panel.top && rect.right<=panel.right && rect.bottom<=panel.bottom,
                        name+" stays inside editor at "+size[0]+"x"+size[1]);
            }
            float stickY=(Float)get(controls,"stickHomeY"),stickR=(Float)get(controls,"stickR");
            check(panel.bottom<stickY-stickR,"new editor row stays above the joystick at "+size[0]);
        }
    }

    private static void visibilitySelectionFromRealEditor() throws Exception {
        for(int[] size:new int[][]{{800,360},{1024,620},{1280,800}}) {
            SizedControls controls=new SizedControls(size[0],size[1]);
            call(controls,"layoutButtons",new Class<?>[]{int.class,int.class},size[0],size[1]);
            call(controls,"startEditing",new Class<?>[]{});
            set(controls,"editorCollapsed",false);
            Canvas initial=new Canvas();
            call(controls,"drawEditor",new Class<?>[]{Canvas.class},initial);
            tap(controls,"manageButtonsRect");drawManager(controls);
            tap(controls,"managerAddRect");drawManager(controls);
            key(controls,KeyEvent.KEYCODE_E);tap(controls,"managerCommitRect");
            Object custom=customByMode(controls,2);
            Canvas canvas=new Canvas();
            call(controls,"drawEditor",new Class<?>[]{Canvas.class},canvas);
            check(canvas.texts.contains("游戏")&&canvas.texts.contains("菜单")&&canvas.texts.contains("始终"),
                    "real editor draws all visibility choices at "+size[0]+"x"+size[1]);
            RectF panel=(RectF)get(controls,"editorBounds");
            RectF[] choices=(RectF[])get(controls,"displayModeRects");
            RectF hit=(RectF)get(controls,"hitSizeRect");
            for(int mode=TouchControls.DISPLAY_GAME;mode<=TouchControls.DISPLAY_ALWAYS;mode++) {
                RectF rect=choices[mode];
                check(rect.width()>0&&rect.height()>0&&rect.left>=panel.left&&rect.top>=panel.top
                        &&rect.right<=panel.right&&rect.bottom<=panel.bottom,
                        "visibility choice stays inside the real editor at "+size[0]+"x"+size[1]);
                check(!(rect.left<hit.right&&rect.right>hit.left&&rect.top<hit.bottom&&rect.bottom>hit.top),
                        "visibility choice does not overlap the hit-size action");
                event(controls,0,rect.centerX(),rect.centerY());event(controls,1,rect.centerX(),rect.centerY());
                check((Integer)get(custom,"displayMode")==mode,
                        "real touch selects visibility mode "+mode+" at "+size[0]+"x"+size[1]);
            }
            float stickTop=(Float)get(controls,"stickHomeY")-(Float)get(controls,"stickR");
            check(panel.bottom<stickTop,"visibility choices do not extend the editor over the joystick");
            tap(controls,"doneRect");
            check(!(Boolean)get(controls,"editing"),"Done finishes editing");
            call(controls,"readButtonDefinitions",new Class<?>[]{String.class},"");
            check((Integer)get(customByMode(controls,2),"displayMode")==TouchControls.DISPLAY_ALWAYS,
                    "Done saves the selected visibility mode");

            call(controls,"startEditing",new Class<?>[]{});set(controls,"editorCollapsed",false);
            set(controls,"selected",button(controls,"抓取"));
            call(controls,"drawEditor",new Class<?>[]{Canvas.class},new Canvas());
            for(RectF rect:choices)check(rect.width()==0&&rect.height()==0,
                    "built-in controls clear custom-only visibility hit areas");
        }
    }

    public static void main(String[] args) throws Exception {
        addChord(new Context());addSequenceAndRestoreBuiltin(new Context());
        customVisibilityAndCameraDrag(new Context());legacyVisibilityMigration(new Context());
        pickerFitsPhoneAndTablet();managerPagingOnlyShowsUsefulAction();editorActionsFitCompactAndTablet();
        visibilitySelectionFromRealEditor();
        System.out.println("PASS: "+checks+" custom button integration assertions (visibility modes, camera drag, legacy migration, mouse chord, sequence, deletion, slots)");
    }
}
