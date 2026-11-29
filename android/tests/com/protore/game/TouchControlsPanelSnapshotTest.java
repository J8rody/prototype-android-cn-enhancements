package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Host SVG trace of the production Canvas calls; deliberately not a device screenshot. */
public final class TouchControlsPanelSnapshotTest {
    private static int checks;
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static Object get(Object owner,String key)throws Exception{Field f=owner.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(owner);}
    private static final class Host implements AdaptiveSettingsPanel.Host {
        final AdaptiveSettingsPanel.Option[] general,touch;
        Host()throws Exception{
            TouchControls view=new TouchControls(new Context());
            general=(AdaptiveSettingsPanel.Option[])get(view,"settings");touch=(AdaptiveSettingsPanel.Option[])get(view,"touchSettings");
        }
        public AdaptiveSettingsPanel.Option[] general(){return general;}public AdaptiveSettingsPanel.Option[] touch(){return touch;}
        public void change(AdaptiveSettingsPanel.Option option,int index){}public void close(){}public void support(){}
        public void restart(){}public void editLayout(){}public boolean restartNeeded(){return false;}
        public String credit(){return SetupActivity.SETTINGS_CREDIT;}
    }
    private static final class TraceCanvas extends Canvas {
        final StringBuilder svg=new StringBuilder();final List<Integer> saves=new ArrayList<>();
        int open,clip;
        private static String number(float value){return String.format(Locale.ROOT,"%.2f",value);}
        private static String color(Paint paint){return String.format(Locale.ROOT,"#%06x",paint.getColor()&0xffffff);}
        private static String alpha(Paint paint){return number((paint.getColor()>>>24)/255f);}
        private static String escape(String value){return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");}
        private static String style(Paint paint){
            String fill=paint.getStyle()==Paint.Style.STROKE?"none":color(paint);
            String stroke=paint.getStyle()==Paint.Style.FILL?"none":color(paint);
            return " fill=\""+fill+"\" stroke=\""+stroke+"\" stroke-width=\""+number(paint.getStrokeWidth())+"\" opacity=\""+alpha(paint)+"\"";
        }
        public void drawColor(int color){svg.append(String.format(Locale.ROOT,"<rect width=\"100%%\" height=\"100%%\" fill=\"#%06x\" opacity=\"%.3f\"/>",color&0xffffff,(color>>>24)/255f));}
        public void drawLine(float x1,float y1,float x2,float y2,Paint p){
            svg.append("<line x1=\"").append(number(x1)).append("\" y1=\"").append(number(y1)).append("\" x2=\"").append(number(x2)).append("\" y2=\"").append(number(y2))
                .append("\" stroke=\"").append(color(p)).append("\" stroke-width=\"").append(number(p.getStrokeWidth())).append("\" opacity=\"").append(alpha(p)).append("\"/>");
        }
        public void drawRect(RectF r,Paint p){drawRoundRect(r,0,0,p);}
        public void drawRoundRect(RectF r,float rx,float ry,Paint p){
            svg.append("<rect x=\"").append(number(r.left)).append("\" y=\"").append(number(r.top)).append("\" width=\"").append(number(r.width())).append("\" height=\"").append(number(r.height()))
                .append("\" rx=\"").append(number(rx)).append("\" ry=\"").append(number(ry)).append("\"").append(style(p)).append("/>");
        }
        public void drawCircle(float x,float y,float r,Paint p){svg.append("<circle cx=\"").append(number(x)).append("\" cy=\"").append(number(y)).append("\" r=\"").append(number(r)).append("\"").append(style(p)).append("/>");}
        public void drawText(String text,float x,float y,Paint p){
            super.drawText(text,x,y,p);
            String align=p.getTextAlign()==Paint.Align.CENTER?"middle":p.getTextAlign()==Paint.Align.RIGHT?"end":"start";
            svg.append("<text x=\"").append(number(x)).append("\" y=\"").append(number(y)).append("\" text-anchor=\"").append(align).append("\" font-size=\"").append(number(p.getTextSize()))
                .append("\" fill=\"").append(color(p)).append("\" opacity=\"").append(alpha(p)).append("\">").append(escape(text)).append("</text>");
        }
        public int save(){saves.add(open);return saves.size();}
        public boolean clipRect(RectF r){
            String id="clip"+(clip++);
            svg.append("<defs><clipPath id=\"").append(id).append("\"><rect x=\"").append(number(r.left)).append("\" y=\"").append(number(r.top)).append("\" width=\"").append(number(r.width())).append("\" height=\"").append(number(r.height())).append("\"/></clipPath></defs><g clip-path=\"url(#").append(id).append(")\">");open++;return true;
        }
        public void restoreToCount(int count){int target=saves.get(count-1);while(open>target){svg.append("</g>");open--;}while(saves.size()>=count)saves.remove(saves.size()-1);}
        String result(int w,int h){return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\""+w+"\" height=\""+h+"\" viewBox=\"0 0 "+w+" "+h+"\"><rect width=\"100%\" height=\"100%\" fill=\"#242126\"/><g font-family=\"Microsoft YaHei UI,Microsoft YaHei,Noto Sans CJK SC,sans-serif\">"+svg+"</g></svg>";}
    }
    private static void snapshot(Path out,String name,int w,int h,float font,boolean bottom)throws Exception{
        AdaptiveSettingsPanel p=new AdaptiveSettingsPanel(1,new Host());
        p.selectCategory(0);p.draw(new Canvas(),w,h,font,new float[]{0,0,0,0});
        check((Boolean)get(p,"sidebar")&&(Boolean)get(p,"dual")&&!(Boolean)get(p,"compact"),
                "tablet layout flags stay fixed at "+w+"x"+h);
        check(Math.abs(p.content.left-p.bounds.left-160)<.1f,"tablet sidebar inset stays fixed at "+w+"x"+h);
        check(Math.abs(p.content.top-p.bounds.top-64)<.1f,"no phone top-tab row at "+w+"x"+h);
        check(p.footer.height()>=44-.1f,"tablet footer minimum stays fixed at "+w+"x"+h);
        check(p.tabs[1].width()<=0&&p.tabs[2].width()>0&&p.tabs[3].width()>0,
                "same three-category sidebar is drawn at "+w+"x"+h);
        p.selectCategory(2);p.draw(new Canvas(),w,h,font,new float[]{0,0,0,0});
        AdaptiveSettingsPanel.Hit left=null,right=null;
        for(AdaptiveSettingsPanel.Hit hit:p.hits)if(hit.option!=null){
            if(hit.option.key().equals("ui_cam"))left=hit;
            if(hit.option.key().equals("ui_edge_sprint_haptic"))right=hit;
        }
        check(left!=null&&right!=null&&right.rect.left>left.rect.right,
                "touch page keeps its two columns at "+w+"x"+h);
        if(bottom)for(int i=0;i<8;i++){
            float x=p.content.centerX(),y=p.content.bottom-4;
            p.touch(new MotionEvent(0,0,new int[]{3},new float[]{x},new float[]{y}));
            p.touch(new MotionEvent(2,0,new int[]{3},new float[]{x},new float[]{p.content.top+4}));
            p.touch(new MotionEvent(1,0,new int[]{3},new float[]{x},new float[]{p.content.top+4}));
            p.draw(new Canvas(),w,h,font,new float[]{0,0,0,0});
        }
        TraceCanvas c=new TraceCanvas();p.draw(c,w,h,font,new float[]{0,0,0,0});
        check(c.texts.contains("关于与支持"),"support header retained in production trace");
        check(c.texts.stream().anyMatch(s->s.contains("编辑触控布局")),"fixed editor retained in production trace");
        check(c.open==0,"all clip layers restored");
        String svg=c.result(w,h);check(svg.contains("#f8d866"),"yellow support/hints present");
        Files.writeString(out.resolve(name+".svg"),svg,StandardCharsets.UTF_8);
    }
    public static void main(String[] args)throws Exception{
        Path out=Path.of(System.getProperty("protore.settingsSnapshots",System.getProperty("java.io.tmpdir")+"/protore-settings-snapshots"));Files.createDirectories(out);
        snapshot(out,"tablet-top",1024,620,1,false);snapshot(out,"tablet-bottom",1024,620,1,true);
        snapshot(out,"phone-long-top",915,412,1,false);snapshot(out,"phone-long-bottom",915,412,1,true);
        snapshot(out,"phone-regular-top",800,450,1,false);snapshot(out,"phone-regular-bottom",800,450,1,true);
        snapshot(out,"narrow-phone",640,360,1,false);snapshot(out,"large-font",800,450,1.35f,false);
        snapshot(out,"small-width",320,480,1,false);
        System.out.println("PASS: "+checks+" production Canvas snapshot assertions (9 host SVG traces; no device execution)");
    }
}
