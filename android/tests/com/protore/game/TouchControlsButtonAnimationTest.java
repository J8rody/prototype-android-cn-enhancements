package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.libsdl.app.SDLActivity;

/** Deterministic timing and real TouchControls routing with Android recording doubles. */
public final class TouchControlsButtonAnimationTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++; if (!ok) throw new AssertionError(message);
    }
    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < .0001f, message + ": " + actual);
    }
    private static Object get(Object object, String key) throws Exception {
        Field f = object.getClass().getDeclaredField(key); f.setAccessible(true); return f.get(object);
    }
    private static void set(Object object, String key, Object value) throws Exception {
        Field f = object.getClass().getDeclaredField(key); f.setAccessible(true); f.set(object, value);
    }
    private static Object button(TouchControls controls, String label) throws Exception {
        for (Object b : (Object[]) get(controls, "buttons")) if (label.equals(get(b, "label"))) return b;
        throw new AssertionError(label);
    }
    private static Canvas draw(TouchControls controls, Object button) throws Exception {
        Canvas c = new Canvas();
        Method m = TouchControls.class.getDeclaredMethod("drawButton", Canvas.class, button.getClass());
        m.setAccessible(true); m.invoke(controls, c, button); return c;
    }
    private static void touch(TouchControls controls, Object button, int action) throws Exception {
        controls.onTouchEvent(new MotionEvent(action, 0, new int[]{3},
                new float[]{(Float) get(button, "cx")}, new float[]{(Float) get(button, "cy")}));
    }
    public static void main(String[] args) throws Exception {
        ButtonPressAnimation motion = new ButtonPressAnimation();
        motion.update(false, false, 0);
        check(!motion.isAnimating(), "idle does not schedule continuous animation");
        motion.update(true, true, 100);
        near(motion.scale(), 1, "press starts at current size");
        motion.update(true, true, 120);
        near(motion.scale(), 1.04f, "halfway through 40ms transition");
        motion.update(true, true, 140);
        near(motion.scale(), 1.08f, "approved 8 percent scale reached");
        near(motion.highlight(), 1, "held highlight complete");
        check(!motion.isAnimating(), "holding does not run a continuous animation");
        motion.update(false, false, 200);
        motion.update(false, false, 220);
        near(motion.scale(), 1.04f, "release halfway");
        float before = motion.scale();
        motion.update(true, true, 220);
        near(motion.scale(), before, "rapid re-press has no visual jump");
        motion.update(true, true, 260);
        near(motion.scale(), 1.08f, "rapid re-press reaches held size");
        motion.update(false, false, 300);
        motion.update(false, false, 340);
        near(motion.scale(), 1, "release restores exact idle size");
        check(!motion.isAnimating(), "release stops frame scheduling");
        motion.reset(true);
        near(motion.scale(), 1, "active toggle is highlighted without staying enlarged");
        near(motion.highlight(), 1, "toggle highlight retained");

        for (String label : new String[]{"攻击", "跳跃", "抓取", "特技", "冲刺", "锁定"}) {
            SystemClock.now = 1000;
            TouchControls controls = new TouchControls(new Context());
            set(controls, "gameMode", true); set(controls, "vibrate", false);
            ((RectF) get(controls, "modeRect")).setEmpty();
            ((RectF) get(controls, "gearRect")).setEmpty();
            Object b = button(controls, label);
            float radius = (Float) get(b, "r");
            draw(controls, b);
            SDLActivity.reset();
            touch(controls, b, 0);
            int dispatched = SDLActivity.keys.size() + SDLActivity.mouse.size();
            check(dispatched > 0, label + " native input is immediate");
            draw(controls, b);
            SystemClock.now = 1020; Canvas halfway = draw(controls, b);
            ButtonPressAnimation animation = (ButtonPressAnimation) get(b, "pressAnimation");
            near(animation.scale(), 1.04f, label + " view uses visual-only interpolation");
            near((Float) get(b, "r"), radius, label + " hit radius stays fixed");
            check(halfway.layerAlphas.size() == 1, label + " animation respects opacity layer");
            check(controls.animationInvalidations > 0, label + " transition requests frames");
            check(SDLActivity.keys.size() + SDLActivity.mouse.size() == dispatched, label + " drawing dispatches no input");
            SystemClock.now = 1040; Canvas held = draw(controls, b);
            check(!animation.isAnimating() && held.bitmaps == 1, label + " stable held state uses cache");
            int cached = ((Map<?, ?>) get(controls, "cache")).size();
            int invalidations = controls.animationInvalidations;
            SystemClock.now = 2000; draw(controls, b);
            check(((Map<?, ?>) get(controls, "cache")).size() == cached, label + " long hold allocates no extra cache");
            check(controls.animationInvalidations == invalidations, label + " no long-hold frame loop");
            touch(controls, b, 1); draw(controls, b);
            SystemClock.now = 2040; draw(controls, b);
            near(animation.scale(), 1, label + " normal release restores size");
            check((Integer) get(b, "pointer") == -1, label + " normal release clears ownership");
            touch(controls, b, 0); draw(controls, b);
            SystemClock.now = 2080; draw(controls, b);
            touch(controls, b, 3);
            near(animation.scale(), 1, label + " cancellation immediately clears visual hold");
            check(!animation.isAnimating(), label + " cancellation stops animation");
        }
        System.out.println("PASS: " + checks + " button animation timing/input/cache assertions (recording doubles)");
    }
}
