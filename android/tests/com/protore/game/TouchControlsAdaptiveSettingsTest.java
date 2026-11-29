package com.protore.game;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/** Layout and gesture contracts against the owning Canvas implementation and actual production settings. */
public final class TouchControlsAdaptiveSettingsTest {
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static Object get(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static final class Host implements AdaptiveSettingsPanel.Host {
        final TouchControls source=new TouchControls(new Context());
        final AdaptiveSettingsPanel.Option[] general,touch;
        int changes,closed,restarted,edited,supported,lastIndex;String lastKey="";boolean pending;
        Host()throws Exception{general=(AdaptiveSettingsPanel.Option[])get(source,"settings");touch=(AdaptiveSettingsPanel.Option[])get(source,"touchSettings");}
        public AdaptiveSettingsPanel.Option[] general(){return general;}
        public AdaptiveSettingsPanel.Option[] touch(){return touch;}
        public void change(AdaptiveSettingsPanel.Option o,int value){
            changes++;lastKey=o.key();lastIndex=value;
            if(value>=0)try{Field f=o.getClass().getDeclaredField("index");f.setAccessible(true);f.setInt(o,value);}catch(Exception e){throw new AssertionError(e);}
            pending|=o.needsRestart();
        }
        public void close(){closed++;}public void restart(){restarted++;}public void editLayout(){edited++;}
        public void support(){supported++;}public boolean restartNeeded(){return pending;}
        public String credit(){return SetupActivity.SETTINGS_CREDIT;}
    }
    private static Canvas draw(AdaptiveSettingsPanel p,int w,int h,float font,float[] safe){Canvas c=new Canvas();p.draw(c,w,h,font,safe);return c;}
    private static final float[] NO_SAFE={0,0,0,0};
    private static void event(AdaptiveSettingsPanel p,int action,float x,float y){p.touch(new MotionEvent(action,0,new int[]{8},new float[]{x},new float[]{y}));}
    private static void tap(AdaptiveSettingsPanel p,RectF r){event(p,0,r.centerX(),r.centerY());event(p,1,r.centerX(),r.centerY());}
    private static boolean inside(RectF outer,RectF r){return r.left>=outer.left-.1f&&r.right<=outer.right+.1f&&r.top>=outer.top-.1f&&r.bottom<=outer.bottom+.1f;}
    private static AdaptiveSettingsPanel.Hit row(AdaptiveSettingsPanel p,String key){for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.option!=null&&key.equals(h.option.key()))return h;throw new AssertionError(key);}
    private static void sizes()throws Exception{
        int[][] sizes={{1024,620},{915,412},{800,360},{736,552},{640,360},{568,320},{420,300},{320,480}};
        for(float density:new float[]{1,2.5f})for(float font:new float[]{1,1.35f,2})for(int[] size:sizes){
            Host host=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(density,host);
            int w=Math.round(size[0]*density),h=Math.round(size[1]*density);
            float[] safe={24*density,8*density,12*density,16*density};
            for(int category=0;category<4;category++){
                p.selectCategory(category);Canvas c=draw(p,w,h,font,safe);
                check(p.bounds.left>=safe[0]&&p.bounds.right<=w-safe[2]&&p.bounds.bottom<=h-safe[3],"safe insets "+size[0]);
                check(inside(p.bounds,p.close)&&inside(p.bounds,p.support)&&inside(p.bounds,p.footer),"fixed controls inside "+size[0]);
                check(p.close.height()>=44*density-.1f&&p.support.height()>=44*density-.1f,"touch targets retained");
                String[] credit=(String[])get(p,"creditLines");check(String.join("",credit).equals(host.credit()),"full credit retained "+size[0]);
                check(p.content.bottom<=p.footer.top&&p.content.height()>0,"list cannot cover footer");
                for(AdaptiveSettingsPanel.Hit hit:p.hits)if(hit.option!=null){
                    check(hit.field.left>=p.content.left-.1f&&hit.field.right<=p.content.right+.1f,"field cannot overlap label column");
                    check(hit.field.height()>=44*density-.1f,"value/slider touch height");
                    check(hit.rect.height()+.1f>=hit.field.height(),"value stays within its row");
                }
                check(c.texts.contains("关于与支持"),"support action remains drawn");
                check(host.changes==0,"layout and sizing never change preferences");
            }
        }
    }
    private static void catalog()throws Exception{
        Host host=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(1,host);Set<String> seen=new HashSet<>();
        for(int category:new int[]{0,2,3}){
            p.selectCategory(category);draw(p,736,552,1,NO_SAFE);
            for(AdaptiveSettingsPanel.Hit hit:p.hits)if(hit.option!=null)check(seen.add(hit.option.key()),"every setting appears exactly once");
        }
        for(AdaptiveSettingsPanel.Option o:host.general)check(seen.contains(o.key()),"all general options retained: "+o.key());
        for(AdaptiveSettingsPanel.Option o:host.touch)check(seen.contains(o.key()),"all touch options retained: "+o.key());
        check(seen.size()==31&&seen.contains(StartupLogoConfig.KEY),"all 30 existing settings plus skip-opening-logo retained exactly once");
        p.selectCategory(0);draw(p,736,552,1,NO_SAFE);
        AdaptiveSettingsPanel.Hit gamma=row(p,"output_gamma");
        check(gamma.slider&&gamma.option.choices()[gamma.option.index()].equals("100%"),
                "gamma setting is a neutral-default slider in picture and performance");
        Host gammaHost=new Host();AdaptiveSettingsPanel gammaPanel=new AdaptiveSettingsPanel(1,gammaHost);
        gammaPanel.selectCategory(0);draw(gammaPanel,736,552,1,NO_SAFE);
        AdaptiveSettingsPanel.Hit gammaRow=row(gammaPanel,"output_gamma");
        event(gammaPanel,0,gammaRow.field.left,gammaRow.field.centerY());
        event(gammaPanel,1,gammaRow.field.left,gammaRow.field.centerY());
        check(gammaHost.lastKey.equals("output_gamma")&&gammaHost.lastIndex==0,
                "gamma slider routes the selected percentage index through the settings host");
        check(SetupActivity.SETTINGS_CREDIT.equals("作者：B站-风流倜傥你杰森；源代码：VinTeRuS"),"exact approved credit");
        check(SetupActivity.SETTINGS_SUPPORT_URL.equals("https://space.bilibili.com/1927576"),"exact browser destination");
    }
    private static void gestures()throws Exception{
        Host h=new Host();AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(1,h);p.selectCategory(3);draw(p,800,360,1,NO_SAFE);
        AdaptiveSettingsPanel.Hit idle=row(p,"ui_auto_hide_seconds");tap(p,idle.field);draw(p,800,360,1,NO_SAFE);
        check(p.popupHits.size()==6,"idle timeout offers all six real values");
        tap(p,p.popupHits.get(2).rect);check(h.lastIndex==2&&h.lastKey.equals("ui_auto_hide_seconds"),"dropdown routes selected index");
        draw(p,800,360,1,NO_SAFE);
        AdaptiveSettingsPanel.Hit toggle=row(p,"ui_hide_mode_button");tap(p,toggle.field);
        check(h.lastKey.equals("ui_hide_mode_button")&&h.lastIndex==1,"switch routes selected index");
        int before=h.changes;draw(p,800,360,1,NO_SAFE);
        event(p,0,p.content.centerX(),p.content.centerY());event(p,2,p.content.centerX(),p.content.top+4);event(p,1,p.content.centerX(),p.content.top+4);
        check(h.changes==before,"scrolling a settings row never selects it");
        float cy=p.close.centerY(),fy=p.footer.top;draw(p,800,360,1,NO_SAFE);
        check(cy==p.close.centerY()&&fy==p.footer.top,"scroll leaves close and credit fixed");
        p.selectCategory(2);draw(p,800,360,1,NO_SAFE);AdaptiveSettingsPanel.Hit camera=row(p,"ui_cam");
        float x=camera.field.right,y=camera.field.centerY();event(p,0,x,y);event(p,1,x,y);
        check(h.lastKey.equals("ui_cam")&&h.lastIndex==4,"slider maps final discrete step without changing range");
        draw(p,800,360,1,NO_SAFE);before=h.changes;camera=row(p,"ui_cam");
        event(p,0,camera.field.left,camera.field.centerY());event(p,3,camera.field.left,camera.field.centerY());event(p,1,camera.field.left,camera.field.centerY());
        check(before==h.changes,"cancelled slider tap never commits");
        event(p,0,camera.field.left,camera.field.centerY());p.touch(new MotionEvent(5,1,new int[]{8,9},new float[]{camera.field.left,500},new float[]{camera.field.centerY(),200}));event(p,1,camera.field.left,camera.field.centerY());
        check(before==h.changes,"second finger cancels pending setting gesture");
        p.selectCategory(1);draw(p,800,360,1,NO_SAFE);tap(p,row(p,"lsfg_multiplier").field);draw(p,800,360,1,NO_SAFE);
        check(p.popupHits.size()==4,"all 0/2/3/4x frame-generation choices retained");
        check(p.back()&&!p.back(),"Back closes choice list before settings");
        draw(p,800,360,1,NO_SAFE);tap(p,p.support);check(h.supported==1,"support button invokes owning browser action");
        tap(p,p.close);check(h.closed==1,"fixed close invokes host");
        h.pending=true;draw(p,800,360,1,NO_SAFE);tap(p,p.restart);check(h.restarted==1,"pending restart stays available");
    }
    private static void switchShape()throws Exception{
        for(float density:new float[]{1,2.5f})for(boolean on:new boolean[]{false,true}){
            Host host=new Host();AdaptiveSettingsPanel panel=new AdaptiveSettingsPanel(density,host);
            for(AdaptiveSettingsPanel.Option[] group:new AdaptiveSettingsPanel.Option[][]{host.general,host.touch})
                for(AdaptiveSettingsPanel.Option option:group)if(option.choices().length==2&&"关闭".equals(option.choices()[0])&&"开启".equals(option.choices()[1])){
                    Field f=option.getClass().getDeclaredField("index");f.setAccessible(true);f.setInt(option,on?1:0);
                }
            int tracks=0;
            for(int category:new int[]{0,2,3}){
                panel.selectCategory(category);Canvas canvas=draw(panel,Math.round(736*density),Math.round(552*density),1,NO_SAFE);
                for(float[] r:canvas.roundRects)if(Math.abs(r[2]-r[0]-50*density)<.01f&&Math.abs(r[3]-r[1]-26*density)<.01f){
                    tracks++;
                    check(Math.abs(r[4]-(r[3]-r[1])/2)<.01f&&Math.abs(r[5]-(r[3]-r[1])/2)<.01f,
                            "switch ends must be semicircles at density "+density+", on="+on);
                }
            }
            check(tracks==11,"all ten existing switches plus skip-opening-logo use the capsule renderer");
        }
    }
    public static void main(String[] args)throws Exception{catalog();sizes();gestures();switchShape();System.out.println("PASS: "+checks+" adaptive settings assertions (catalog, sizes, fonts, safe areas, input, credit, URL, capsule switches)");}
}
