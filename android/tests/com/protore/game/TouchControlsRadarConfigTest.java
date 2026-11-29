package com.protore.game;
import android.content.Context;
import android.content.SharedPreferences;

/** Launcher preference contract; resource transactions are exercised by RadarArchivePatchTest. */
public final class TouchControlsRadarConfigTest {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        Context context=new Context();SharedPreferences prefs=context.getSharedPreferences("controls",0);
        check(prefs.getInt(RadarPositionConfig.KEY,RadarPositionConfig.DEFAULT_INDEX)==0,"default preserves files until a backup exists");
        check(RadarPositionConfig.CHOICES.length==3,"restore/left/right choices");
        check(RadarPositionConfig.choice(1).equals("左上角")&&RadarPositionConfig.choice(2).equals("右上角"),"left/right labels");
        check(RadarPositionConfig.choice(0).contains("恢复修改前"),"first choice restores this directory's original HUD");
        for(int mode=0;mode<=2;mode++){
            prefs.edit().putInt(RadarPositionConfig.KEY,mode).apply();
            check(prefs.getInt(RadarPositionConfig.KEY,-1)==mode,"chosen mode persists");
            prefs.edit().putInt(SetupActivity.PREF_SKIP_LAUNCH,1).apply();
            check(RadarPositionConfig.sanitizeIndex(prefs.getInt(RadarPositionConfig.KEY,-1))==mode,"skipping launcher retains patch preference");
            check(prefs.getInt(StartupLogoConfig.KEY,0)==0,"independent of opening-logo option");
            int calls=CheatBridge.initializeCalls;new TouchControls(context);
            check(CheatBridge.initializeCalls==calls+1,"accepted ordinary cheat initialization preserved");
        }
        for(int bad:new int[]{-1,3,99,Integer.MIN_VALUE,Integer.MAX_VALUE}){
            check(RadarPositionConfig.sanitizeIndex(bad)==0,"invalid index cannot apply a new HUD override");
        }
        check(RadarPositionConfig.DESCRIPTION.contains("自动修改 art.rcf"),"page discloses actual file update");
        check(RadarPositionConfig.FILE_NOTICE.contains("备份")&&RadarPositionConfig.FILE_NOTICE.contains("临时"),"page explains backup and temporary space");
        System.out.println("PASS: "+checks+" radar archive selection/persistence assertions (Activity dialog not device-tested)");
    }
}
