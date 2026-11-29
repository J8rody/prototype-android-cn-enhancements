package com.protore.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import java.lang.reflect.Field;

/** Exercises the real interface category, toggle, persistence and restart flag. */
public final class TouchControlsStartupLogoTest {
    private static int checks;
    private static final String KEY="ui_skip_intro_logos";
    private static void check(boolean ok,String text){checks++;if(!ok)throw new AssertionError(text);}
    private static Object get(Object object,String name)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}
    private static AdaptiveSettingsPanel.Option option(TouchControls view)throws Exception{
        for(AdaptiveSettingsPanel.Option option:(AdaptiveSettingsPanel.Option[])get(view,"settings"))if(KEY.equals(option.key()))return option;
        throw new AssertionError("Interface settings have no skip-opening-logo option");
    }
    private static void tap(AdaptiveSettingsPanel p,float x,float y){
        p.touch(new android.view.MotionEvent(0,0,new int[]{7},new float[]{x},new float[]{y}));
        p.touch(new android.view.MotionEvent(1,0,new int[]{7},new float[]{x},new float[]{y}));
    }
    public static void main(String[] args)throws Exception{
        Context context=new Context();SharedPreferences prefs=context.getSharedPreferences("controls",0);
        TouchControls view=new TouchControls(context);AdaptiveSettingsPanel.Option option=option(view);
        check(option.index()==0,"opening logos are preserved by default");
        check(option.needsRestart(),"skip-logo changes take effect on a fresh launch");
        check(option.choices().length==2&&option.choices()[0].equals("关闭")&&option.choices()[1].equals("开启"),"toggle has the same close/open contract as other switches");
        check(StartupLogoConfig.ENV.equals("PROTORE_SKIP_INTRO_LOGOS"),"Java/native launch variable contract");
        check(StartupLogoConfig.environmentValue(0).equals("0")&&StartupLogoConfig.environmentValue(1).equals("1"),"launch publishes explicit enabled/disabled values");
        SettingsTestDriver.category(view,3);
        AdaptiveSettingsPanel.Hit hit=SettingsTestDriver.row(view,KEY);
        check(hit!=null,"new option belongs to the interface category");
        SettingsTestDriver.tap(view,hit.field.centerX(),hit.field.centerY());
        check(option.index()==1&&prefs.getInt(KEY,-1)==1,"real toggle persists the enabled index");
        check((Boolean)get(view,"restartNeeded"),"owning change handler marks a restart");
        check(prefs.getInt(SetupActivity.PREF_SKIP_LAUNCH,0)==0,"skip-opening-logo does not change skip-launcher preference");
        view=new TouchControls(context);check(option(view).index()==1,"enabled state survives view recreation");
        SettingsTestDriver.category(view,3);hit=SettingsTestDriver.row(view,KEY);
        SettingsTestDriver.tap(view,hit.field.centerX(),hit.field.centerY());
        check(option(view).index()==0&&prefs.getInt(KEY,-1)==0,"toggle can restore normal opening logos");
        for(int[] size:new int[][]{{1024,620},{800,450},{640,360},{568,320}}){
            AdaptiveSettingsPanel panel=(AdaptiveSettingsPanel)get(view,"settingsPanel");
            panel.selectCategory(3);panel.draw(new Canvas(),size[0],size[1],1,new float[]{0,0,0,0});
            check(panel.hits.stream().anyMatch(h->h.option!=null&&KEY.equals(h.option.key())),"interface catalog includes skip logo at "+size[0]);
            panel.selectCategory(0);panel.draw(new Canvas(),size[0],size[1],1,new float[]{0,0,0,0});
            check(panel.hits.stream().noneMatch(h->h.option!=null&&KEY.equals(h.option.key())),"skip logo is not duplicated under performance");
            panel.selectCategory(2);panel.draw(new Canvas(),size[0],size[1],1,new float[]{0,0,0,0});
            check(panel.hits.stream().noneMatch(h->h.option!=null&&KEY.equals(h.option.key())),"skip logo is not duplicated under touch");
        }
        for(int bad:new int[]{-1,2,999,Integer.MIN_VALUE,Integer.MAX_VALUE}){
            prefs.edit().putInt(KEY,bad).apply();view=new TouchControls(context);
            check(option(view).index()==0,"invalid stored value must leave opening logos enabled");
            check(StartupLogoConfig.environmentValue(bad).equals("0"),"invalid launch value also retains opening logos");
        }
        AdaptiveSettingsPanel.Option[] settings=(AdaptiveSettingsPanel.Option[])get(view,"settings");
        check(settings[settings.length-1].key().equals("lsfg_dll"),"existing DLL picker last-index contract is preserved");
        System.out.println("PASS: "+checks+" opening-logo interface/persistence/restart assertions");
    }
}
