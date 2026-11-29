package com.protore.game;

import android.graphics.Canvas;
import android.graphics.RadialGradient;
import java.util.List;

/** Production painter geometry/compositing checks with recording doubles; not Android pixel rendering. */
public final class TouchControlsHudStyleTest {
    private static int checks;
    private static void check(boolean condition,String message) {
        checks++;if(!condition)throw new AssertionError(message);
    }
    private static void near(float actual,float expected,String message) {
        check(Math.abs(actual-expected)<.001f,message+": "+actual+" != "+expected);
    }
    public static void main(String[] args) {
        PrototypeButtonPainter painter=new PrototypeButtonPainter();
        for(float radius:new float[]{22,46,138}) {
            for(boolean pressed:new boolean[]{false,true}) {
                Canvas c=new Canvas();painter.draw(c,160,160,radius,1,"攻击",pressed,null);
                int ringIndex=c.pathArcs.size()-1;
                check(c.pathArcs.size()==(pressed?1:2),"one border path, plus idle-only exterior shadow");
                List<float[]> arcs=c.pathArcs.get(ringIndex);
                check(arcs.size()==7,"one complete outer circle and six inner arcs");
                near(arcs.get(0)[5],360,"continuous circular outside contour");
                for(int i=0;i<3;i++) {
                    float[] wide=arcs.get(1+i*2),thin=arcs.get(2+i*2);
                    near(wide[4],-64+i*120,"120-degree repeated geometry");
                    near(wide[5],68,"wide arc angle");
                    near(thin[5],52,"thin arc angle");
                    near((wide[2]-wide[0])*.5f,radius*.838f,"wide arc inner radius");
                    near((thin[2]-thin[0])*.5f,radius*.964f,"thin arc inner radius");
                    near((wide[0]+wide[2])*.5f,160,"common horizontal center");
                    near((wide[1]+wide[3])*.5f,160,"common vertical center");
                }
                check(c.pathStyles.get(ringIndex)==android.graphics.Paint.Style.FILL,"border is a filled silhouette, no extra stroke");
                check(c.pathFillTypes.get(ringIndex)==android.graphics.Path.FillType.EVEN_ODD,"inner contour cuts a hole in the single border");
                check(c.pathFilters.get(ringIndex)==null&&c.pathShaders.get(ringIndex)==null,"crisp border independent of glow");
                check(c.bitmaps==(pressed?1:0),"scan texture appears only while held");
                if(pressed)check(c.bitmapAlphas.get(0)==115&&c.clippedPaths==1,"approved 45 percent scan opacity, clipped inside ring");
                near(c.circleRadii.get(c.circleRadii.size()-1),radius*.995f,"translucent interior reaches outer silhouette");
                check(c.texts.size()==1&&"攻击".equals(c.texts.get(0)),"label retained");
                check(c.pathColors.get(ringIndex)==(pressed?0xfaffe2cb:0x9eff1b15),"translucent pure red idle / warm white held border");
                RadialGradient glow=(RadialGradient)c.circleShaders.get(0);
                check((glow.colors[2]>>>24)==(pressed?156:32),"approved subtle idle versus strong held bloom");
                if(!pressed){
                    List<float[]> shadow=c.pathArcs.get(0);
                    near((shadow.get(0)[2]-shadow.get(0)[0])*.5f,radius*1.14f,"shadow stays within cache bounds");
                    near((shadow.get(1)[2]-shadow.get(1)[0])*.5f,radius*.998f,"shadow excludes translucent interior");
                    check(c.pathFillTypes.get(0)==android.graphics.Path.FillType.EVEN_ODD,"shadow only outside ring");
                }
            }
        }
        Canvas sprint=new Canvas();painter.draw(sprint,60,60,29,1,"边缘冲刺",true,"开启");
        check(sprint.texts.size()==2&&sprint.texts.get(1).equals("开启"),"sprint toggle retains second line");
        Canvas custom=new Canvas();painter.draw(custom,80,80,22,1,"Ctrl+Shift+E",false,null);
        check(custom.textPositions.get(0)[2]<14,"long custom label shrinks to fit");
        System.out.println("PASS: "+checks+" HUD geometry and compositing assertions (recording doubles, no device rendering)");
    }
}
