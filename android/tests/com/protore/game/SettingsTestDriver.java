package com.protore.game;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Drive the production settings through real input routing, including scrolling to a row. */
final class SettingsTestDriver {
    static AdaptiveSettingsPanel panel(TouchControls view)throws Exception {
        Field f=TouchControls.class.getDeclaredField("settingsPanel");f.setAccessible(true);return (AdaptiveSettingsPanel)f.get(view);
    }
    static Canvas draw(TouchControls view)throws Exception {
        Canvas canvas=new Canvas();Method m=TouchControls.class.getDeclaredMethod("drawPanel",Canvas.class);m.setAccessible(true);m.invoke(view,canvas);return canvas;
    }
    static void event(TouchControls view,int action,float x,float y){view.onTouchEvent(new MotionEvent(action,0,new int[]{77},new float[]{x},new float[]{y}));}
    static void tap(TouchControls view,float x,float y){event(view,0,x,y);event(view,1,x,y);}
    static void category(TouchControls view,int value)throws Exception {
        Field f=TouchControls.class.getDeclaredField("panelOpen");f.setAccessible(true);f.set(view,true);
        draw(view);AdaptiveSettingsPanel p=panel(view);
        if(p.tabs[value].width()>0){RectF r=p.tabs[value];tap(view,r.centerX(),r.centerY());}
        else p.selectCategory(value); // Wide-screen picture and frame-generation share one page.
        draw(view);
    }
    static AdaptiveSettingsPanel.Hit row(TouchControls view,String key)throws Exception {
        AdaptiveSettingsPanel p=panel(view);
        for(int tries=0;tries<24;tries++){
            draw(view);
            AdaptiveSettingsPanel.Hit found=null;
            for(AdaptiveSettingsPanel.Hit h:p.hits)if(h.option!=null&&h.option.key().equals(key)){found=h;break;}
            if(found==null)throw new AssertionError("Setting not in category: "+key);
            if(found.field.top>=p.content.top&&found.field.bottom<=p.content.bottom)return found;
            float start=p.content.centerY(),delta=p.content.height()*.55f;
            event(view,0,p.content.centerX(),start);
            float end=start+(found.field.top<p.content.top?delta:-delta);
            event(view,2,p.content.centerX(),end);event(view,1,p.content.centerX(),end);
        }
        throw new AssertionError("Unable to scroll to "+key);
    }
    static void choose(TouchControls view,String key,int index)throws Exception {
        AdaptiveSettingsPanel.Hit h=row(view,key);
        if(h.slider){
            float x=h.field.left+h.field.width()*index/(h.option.choices().length-1);
            tap(view,x,h.field.centerY());draw(view);return;
        }
        tap(view,h.field.centerX(),h.field.centerY());draw(view);
        AdaptiveSettingsPanel p=panel(view);
        for(AdaptiveSettingsPanel.Hit choice:p.popupHits)if(choice.action==index){
            tap(view,choice.rect.centerX(),choice.rect.centerY());draw(view);return;
        }
        throw new AssertionError("Choice not found: "+key+"/"+index);
    }
}
