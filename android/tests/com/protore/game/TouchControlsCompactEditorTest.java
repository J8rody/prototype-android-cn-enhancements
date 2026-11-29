package com.protore.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Compact phone editor must leave touch controls reachable and retain the tablet editor geometry. */
public final class TouchControlsCompactEditorTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static Object get(Object object, String name) throws Exception {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(object);
            } catch (NoSuchFieldException ignored) {
                // Walk the owner type for private production fields.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void set(Object object, String name, Object value) throws Exception {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(object, value);
                return;
            } catch (NoSuchFieldException ignored) {
                // Walk the owner type for private production fields.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void invoke(Object object, String name, Class<?>[] types, Object... values) throws Exception {
        Method method = object.getClass().getSuperclass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        method.invoke(object, values);
    }

    private static boolean overlaps(RectF a, float left, float top, float right, float bottom) {
        return a.left < right && a.right > left && a.top < bottom && a.bottom > top;
    }

    private static final class SizableControls extends TouchControls {
        final int width, height;
        SizableControls(int width, int height) {
            super(new Context());
            this.width = width;
            this.height = height;
        }
        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
    }

    private static void phones() throws Exception {
        for (int[] size : new int[][]{{915, 412}, {800, 360}, {736, 412}, {640, 360}}) {
            SizableControls controls = new SizableControls(size[0], size[1]);
            invoke(controls, "layoutButtons", new Class<?>[]{int.class, int.class}, size[0], size[1]);
            invoke(controls, "startEditing", new Class<?>[]{});
            check((Boolean)get(controls, "editorCollapsed"), "phone editor opens compact at " + size[0]);
            invoke(controls, "drawEditor", new Class<?>[]{Canvas.class}, new Canvas());
            RectF panel = (RectF)get(controls, "editorBounds");
            float stickX = (Float)get(controls, "stickHomeX");
            float stickY = (Float)get(controls, "stickHomeY");
            float stickR = (Float)get(controls, "stickR");
            check(panel.height() <= 50, "collapsed phone bar stays shallow at " + size[0]);
            check(!overlaps(panel, stickX - stickR, stickY - stickR, stickX + stickR, stickY + stickR),
                    "collapsed bar leaves the joystick editable at " + size[0]);
            Object[] buttons = (Object[])get(controls, "buttons");
            for (Object button : buttons) {
                float cx = (Float)get(button, "cx");
                float cy = (Float)get(button, "cy");
                float radius = (Float)get(button, "r");
                check(!overlaps(panel, cx - radius, cy - radius, cx + radius, cy + radius),
                        "collapsed bar leaves " + get(button, "label") + " reachable at " + size[0]);
            }
            set(controls, "editorCollapsed", false);
            set(controls, "selected", buttons[2]);
            invoke(controls, "drawEditor", new Class<?>[]{Canvas.class}, new Canvas());
            panel = (RectF)get(controls, "editorBounds");
            check(panel.bottom < stickY - stickR, "expanded tools stop above the joystick at " + size[0]);
            check(panel.contains(((RectF)get(controls, "collapseRect")).centerX(),
                    ((RectF)get(controls, "collapseRect")).centerY()), "expanded tools remain dismissible");
        }
    }

    private static void tablet() throws Exception {
        SizableControls controls = new SizableControls(1024, 620);
        invoke(controls, "layoutButtons", new Class<?>[]{int.class, int.class}, 1024, 620);
        invoke(controls, "startEditing", new Class<?>[]{});
        check(!(Boolean)get(controls, "editorCollapsed"), "tablet keeps the full editor open");
        invoke(controls, "drawEditor", new Class<?>[]{Canvas.class}, new Canvas());
        RectF panel = (RectF)get(controls, "editorBounds");
        check(Math.abs(panel.width() - 360) < .1f && Math.abs(panel.height() - 336) < .1f,
                "tablet editor retains the established panel geometry");
    }

    public static void main(String[] args) throws Exception {
        phones();
        tablet();
        System.out.println("PASS: " + checks + " compact layout editor assertions (phone access, collapse, tablet preservation)");
    }
}
