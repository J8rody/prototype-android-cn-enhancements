package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/** One tablet settings layout contract across tablet and phone-sized landscape viewports. */
public final class TouchControlsDualSettingsTest {
    private static int checks;
    private static final String[] LEFT={"ui_cam","ui_invert","ui_auto_camera_restore","ui_camera_restore_seconds","ui_drag_slop","ui_wheel_gain","ui_stick_mode","ui_stick_deadzone","ui_sprint_threshold_v2"};
    private static final String[] RIGHT={"ui_edge_sprint_haptic","ui_edge_sprint_haptic_strength","ui_vibrate","ui_scale","ui_opacity","ui_pad_hide","ui_power_buttons"};
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Object get(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static final class Host implements AdaptiveSettingsPanel.Host {
        final TouchControls controls=new TouchControls(new Context());
        final AdaptiveSettingsPanel.Option[] general,touch;int edits,changes,closes,supports;
        Host()throws Exception{general=(AdaptiveSettingsPanel.Option[])get(controls,"settings");touch=(AdaptiveSettingsPanel.Option[])get(controls,"touchSettings");}
        public AdaptiveSettingsPanel.Option[] general(){return general;}public AdaptiveSettingsPanel.Option[] touch(){return touch;}
        public void change(AdaptiveSettingsPanel.Option o,int v){changes++;}public void close(){closes++;}public void support(){supports++;}
        public void restart(){}public void editLayout(){edits++;}public boolean restartNeeded(){return false;}public String credit(){return SetupActivity.SETTINGS_CREDIT;}
    }
    private static Canvas draw(AdaptiveSettingsPanel p,int w,int h,float font,float[] safe){Canvas c=new Canvas();p.draw(c,w,h,font,safe);return c;}
    private static Canvas draw(AdaptiveSettingsPanel p,int w,int h){return draw(p,w,h,1,new float[]{0,0,0,0});}
    private static AdaptiveSettingsPanel.Hit row(AdaptiveSettingsPanel p,String key){for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.option!=null&&h.option.key().equals(key))return h;throw new AssertionError(key);}
    private static AdaptiveSettingsPanel.Hit editor(AdaptiveSettingsPanel p){for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.action==103)return h;throw new AssertionError("editor");}
    private static void event(AdaptiveSettingsPanel p,int action,float x,float y){p.touch(new MotionEvent(action,0,new int[]{5},new float[]{x},new float[]{y}));}
    private static void tap(AdaptiveSettingsPanel p,RectF r){event(p,0,r.centerX(),r.centerY());event(p,1,r.centerX(),r.centerY());}
    private static void scroll(AdaptiveSettingsPanel p){float x=p.content.centerX(),y=p.content.bottom-5;event(p,0,x,y);event(p,2,x,p.content.top+5);event(p,1,x,p.content.top+5);}
    private static boolean textColor(Canvas c,String text,int color){for(int i=0;i<c.texts.size();i++)if(c.texts.get(i).equals(text)&&c.textColors.get(i)==color)return true;return false;}
    private static void fixedTabletLayoutAcrossDevices()throws Exception{
        int[][] sizes={{1024,620},{915,412},{800,450},{736,552},{640,360},{568,320}};
        for(int[] size:sizes)for(float font:new float[]{1,2}){
            Host host=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(1,host);
            Canvas picture; p.selectCategory(0); picture=draw(p,size[0],size[1],font,new float[]{0,0,0,0});
            check(Math.abs(p.content.left-p.bounds.left-160)<.1f,"tablet sidebar width and content inset stay fixed at "+size[0]);
            check(Math.abs(p.content.top-p.bounds.top-64)<.1f,"phone uses tablet header with no top tab row at "+size[0]);
            check(p.footer.height()>=44-.1f,"phone uses tablet footer minimum at "+size[0]);
            check(Math.abs(p.tabs[0].left-p.bounds.left-10)<.1f
                    &&Math.abs(p.tabs[0].top-p.bounds.top-80)<.1f
                    &&Math.abs(p.tabs[0].height()-48)<.1f,"first category stays in the left sidebar at "+size[0]);
            check(p.tabs[1].width()<=0,"frame settings remain combined instead of a separate top tab at "+size[0]);
            check(p.tabs[2].width()>0&&p.tabs[3].width()>0,"touch and interface stay in the sidebar at "+size[0]);
            check(picture.texts.contains("画面与性能")&&row(p,"lsfg_multiplier").rect.left>row(p,"render_height").rect.right,
                    "combined picture/frame page uses two columns at "+size[0]);
            check(row(p,"fps_limit").rect.left==row(p,"render_height").rect.left
                            &&row(p,"fps_limit").rect.right<row(p,"lsfg_multiplier").rect.left,
                    "picture settings stay in the left group at "+size[0]);

            p.selectCategory(2);draw(p,size[0],size[1],font,new float[]{0,0,0,0});
            float left=row(p,LEFT[0]).rect.left,right=row(p,RIGHT[0]).rect.left;
            check(row(p,LEFT[0]).rect.right<right,"phone keeps touch settings in two columns at "+size[0]+" font "+font);
            for(String key:LEFT)check(row(p,key).rect.left==left,"left-column membership "+key);
            for(String key:RIGHT)check(row(p,key).rect.left==right,"right-column membership "+key);
            check(row(p,LEFT[0]).rect.top==row(p,RIGHT[0]).rect.top,"both columns start together");
        }
    }
    private static void toolbarAndHints()throws Exception{
        Host h=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(1,h);p.selectCategory(2);Canvas c=draw(p,915,412);
        RectF e=editor(p).rect;float top=e.top,bottom=e.bottom,foot=p.footer.top;
        check(e.bottom<=p.content.top,"layout editor must be fixed above the scrollable list");
        check(e.top>=p.bounds.top&&e.left>=p.bounds.left&&e.height()>=44,"editor stays in panel with a full touch target");
        check(textColor(c,"关于与支持",0xfff8d866),"support entry must be the approved bright yellow");
        int hints=0;for(int i=0;i<c.texts.size();i++)if(c.texts.get(i).equals("需关闭系统“重定向振动”")){hints++;check(c.textColors.get(i)==0xfff8d866,"system vibration requirement stays noticeable");}
        check(hints==2,"ordinary and sprint feedback both explain redirection setting");
        scroll(p);draw(p,915,412);
        check(editor(p).rect.top==top&&editor(p).rect.bottom==bottom&&p.footer.top==foot,"scroll cannot move editor or credit");
        check(h.changes==0,"scroll never changes a setting");
        tap(p,editor(p).rect);check(h.edits==1,"fixed editor is clickable while list is scrolled");
        event(p,0,e.centerX(),e.centerY());event(p,3,e.centerX(),e.centerY());event(p,1,e.centerX(),e.centerY());
        check(h.edits==1,"cancelled editor gesture does not open editor");
        p.selectCategory(2);draw(p,915,412);tap(p,row(p,"ui_edge_sprint_haptic_strength").field);draw(p,915,412);
        tap(p,editor(p).rect);check(h.edits==1,"a picker blocks the toolbar behind it");
        p.selectCategory(3);draw(p,915,412);check(p.hits.stream().noneMatch(hit->hit.action==103),"editor only belongs to touch page");
        tap(p,p.support);check(h.supports==1,"yellow support still invokes same browser action");
    }
    private static void sizes()throws Exception{
        int[][] sizes={{1024,620},{915,412},{800,450},{800,360},{736,552},{680,400},{640,360},{568,320},{420,300},{360,640},{320,480}};
        for(float density:new float[]{1,2.5f})for(float font:new float[]{1,1.35f,2})for(int[] size:sizes){
            Host h=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(density,h);p.selectCategory(2);
            int w=Math.round(size[0]*density),height=Math.round(size[1]*density);
            Canvas c=draw(p,w,height,font,new float[]{24*density,8*density,12*density,16*density});
            check(p.content.height()>0&&p.content.bottom<=p.footer.top,"list remains above credit "+size[0]+" font "+font);
            check(editor(p).rect.bottom<=p.content.top+.1f,"toolbar/list separation at "+size[0]);
            check(String.join("",(String[])get(p,"creditLines")).equals(h.credit()),"full credit at "+size[0]);
            Set<String> keys=new HashSet<>();
            for(AdaptiveSettingsPanel.Hit hit:p.hits)if(hit.option!=null){
                check(keys.add(hit.option.key()),"setting drawn once");
                check(hit.field.left>=hit.rect.left-.1f&&hit.field.right<=hit.rect.right+.1f,"control within column");
                check(hit.field.height()+.1f>=44*density&&hit.rect.height()+.1f>=hit.field.height(),"touch target and row height at "+size[0]+"/"+hit.option.key());
            }
            check(keys.size()==16,"all sixteen touch settings survive reflow");
            check(textColor(c,"关于与支持",0xfff8d866),"support stays yellow at all sizes");
        }
    }
    private static void ownerIntegration()throws Exception{
        Context context=new Context();TouchControls controls=new TouchControls(context);SettingsTestDriver.category(controls,2);
        AdaptiveSettingsPanel p=SettingsTestDriver.panel(controls);
        for(AdaptiveSettingsPanel.Option option:(AdaptiveSettingsPanel.Option[])get(controls,"touchSettings")){
            SettingsTestDriver.draw(controls);AdaptiveSettingsPanel.Hit h=SettingsTestDriver.row(controls,option.key());
            int expected=(option.index()+1)%option.choices().length;
            if(option.choices().length==2&&"关闭".equals(option.choices()[0]))SettingsTestDriver.tap(controls,h.field.centerX(),h.field.centerY());
            else SettingsTestDriver.choose(controls,option.key(),expected);
            check(context.getSharedPreferences("controls",0).getInt(option.key(),-1)==expected,"new layout keeps owning setting persistence: "+option.key());
        }
        SettingsTestDriver.draw(controls);RectF e=editor(p).rect;SettingsTestDriver.tap(controls,e.centerX(),e.centerY());
        check((Boolean)get(controls,"editing")&&!(Boolean)get(controls,"panelOpen"),"real fixed editor enters existing editor flow");
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0&&args[0].equals("toolbar"))toolbarAndHints();
        else if(args.length>0&&args[0].equals("columns"))fixedTabletLayoutAcrossDevices();
        else{fixedTabletLayoutAcrossDevices();toolbarAndHints();sizes();ownerIntegration();}
        System.out.println("PASS: "+checks+" fixed tablet settings layout assertions");
    }
}
