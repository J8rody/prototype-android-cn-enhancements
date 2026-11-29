package com.protore.game;

/** Explicit time tests for countdown/fade scheduling without sleeping or relying on rendering frequency. */
public final class TouchControlsIdleTimerTest {
    private static int checks;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        TouchIdleFade fade=new TouchIdleFade(0);
        check(fade.alpha(90000,false)==1 && fade.nextDelay(90000,false)==-1,"disabled timer never fades or schedules redraws");
        fade.setSeconds(2,0);
        check(fade.nextDelay(0,false)==2000,"idle timer sleeps until chosen deadline");
        check(fade.nextDelay(1999,false)==1,"deadline scheduling retains sub-second accuracy");
        check(fade.nextDelay(2000,false)==16,"only active fade schedules animation frames");
        check(fade.nextDelay(2179,false)==1 && fade.nextDelay(2180,false)==-1,"animation scheduling stops exactly when fully hidden");
        fade.touch(2,3000);
        check(fade.alpha(99999,false)==1 && fade.nextDelay(99999,false)==-1,"held fingers stay visible without redraw timer");
        fade.touch(1,100000);check(fade.alpha(999999,false)==1,"last remaining finger prevents idle timeout");
        fade.touch(0,1000000);check(fade.nextDelay(1000000,false)==2000,"final release starts a fresh countdown");
        check(fade.alpha(2000000,true)==1 && fade.nextDelay(2000000,true)==-1,"settings or editor pins visibility without a timer");
        fade.touch(1,2000000);fade.clearFingers();
        check(fade.alpha(2002180,false)==0,"focus cleanup does not masquerade as a fresh screen touch");
        fade.setSeconds(2,3000000);check(fade.alpha(3000000,false)==0,"unrelated settings refresh does not reset unchanged idle timing");
        fade.setSeconds(3,4000000);check(fade.alpha(4000000,false)==1 && fade.nextDelay(4000000,false)==3000,"changing timeout starts the newly chosen interval");
        for(int seconds=1;seconds<=5;seconds++){
            TouchIdleFade f=new TouchIdleFade(0);f.setSeconds(seconds,0);float previous=1;
            for(long now:new long[]{-1,0,seconds*1000L-1,seconds*1000L,seconds*1000L+1,seconds*1000L+90,seconds*1000L+179,seconds*1000L+180,999999}){
                float alpha=f.alpha(now,false);check(alpha>=0 && alpha<=1 && alpha<=previous,"opacity stays bounded and decreases monotonically");previous=alpha;
            }
        }
        fade.setSeconds(99,5000000);check(fade.nextDelay(5000000,false)==5000,"timeout is bounded to five seconds");
        fade.setSeconds(-1,5000000);check(fade.alpha(99999999,false)==1,"negative timeout safely disables auto-hide");
        System.out.println("PASS: "+checks+" touch-idle timer assertions");
    }
}
