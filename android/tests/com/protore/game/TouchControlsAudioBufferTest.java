package com.protore.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.view.MotionEvent;
import java.lang.reflect.Field;

/** Exercise the real settings entry, persisted indices, restart flag and native launch values. */
public final class TouchControlsAudioBufferTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    private static Object get(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(owner);
    }
    private static AdaptiveSettingsPanel.Option option(TouchControls controls) throws Exception {
        for (AdaptiveSettingsPanel.Option o : (AdaptiveSettingsPanel.Option[]) get(controls, "settings"))
            if (AudioBufferConfig.KEY.equals(o.key())) return o;
        throw new AssertionError("Audio option missing");
    }
    private static void tap(AdaptiveSettingsPanel panel, float x, float y) {
        panel.touch(new MotionEvent(0, 0, new int[] {7}, new float[] {x}, new float[] {y}));
        panel.touch(new MotionEvent(1, 0, new int[] {7}, new float[] {x}, new float[] {y}));
    }
    private static void scrollTo(AdaptiveSettingsPanel panel, AdaptiveSettingsPanel.Hit target) {
        for (int attempt = 0; attempt < 8 && target.field.bottom > panel.content.bottom; attempt++) {
            float x = panel.content.centerX(), start = panel.content.bottom - 4, end = panel.content.top + 4;
            panel.touch(new MotionEvent(0, 0, new int[] {7}, new float[] {x}, new float[] {start}));
            panel.touch(new MotionEvent(2, 0, new int[] {7}, new float[] {x}, new float[] {end}));
            panel.touch(new MotionEvent(1, 0, new int[] {7}, new float[] {x}, new float[] {end}));
            panel.draw(new Canvas(), 1024, 620, 1, new float[] {0, 0, 0, 0});
            for (AdaptiveSettingsPanel.Hit hit : panel.hits)
                if (hit.option != null && AudioBufferConfig.KEY.equals(hit.option.key())) target = hit;
        }
    }
    public static void main(String[] args) throws Exception {
        check(AudioBufferConfig.ENV.equals("PROTORE_AUDIO_BUFFER_QUANTA"), "native environment contract");
        Context context = new Context();
        SharedPreferences prefs = context.getSharedPreferences("controls", 0);
        TouchControls controls = new TouchControls(context);
        check(option(controls).index() == 1, "experimental build starts with four quanta");
        check(option(controls).needsRestart(), "buffer changes require restart");
        int[] targets = {6, 4, 3};
        for (int selected : new int[] {2, 0, 1}) {
            AdaptiveSettingsPanel panel = (AdaptiveSettingsPanel) get(controls, "settingsPanel");
            panel.selectCategory(0);
            panel.draw(new Canvas(), 1024, 620, 1, new float[] {0, 0, 0, 0});
            AdaptiveSettingsPanel.Hit row = null;
            for (AdaptiveSettingsPanel.Hit hit : panel.hits)
                if (hit.option != null && AudioBufferConfig.KEY.equals(hit.option.key())) row = hit;
            scrollTo(panel, row);
            row = null;
            for (AdaptiveSettingsPanel.Hit hit : panel.hits)
                if (hit.option != null && AudioBufferConfig.KEY.equals(hit.option.key())) row = hit;
            check(row != null && row.field.bottom <= panel.content.bottom,
                    "audio option appears in picture/performance page at tablet viewport");
            tap(panel, row.field.centerX(), row.field.centerY());
            panel.draw(new Canvas(), 1024, 620, 1, new float[] {0, 0, 0, 0});
            check(panel.popupHits.size() == 3, "all three buffer choices offered; got=" + panel.popupHits.size()
                    + " fieldY=" + row.field.top + ":" + row.field.bottom + " contentY="
                    + panel.content.top + ":" + panel.content.bottom + " x=" + row.field.centerX()
                    + " action=" + (panel.hits.contains(row)) + " scroll=" + get(panel,"scroll"));
            AdaptiveSettingsPanel.Hit item = panel.popupHits.get(selected);
            tap(panel, item.rect.centerX(), item.rect.centerY());
            check(option(controls).index() == selected, "real dropdown changes correct option");
            check(prefs.getInt(AudioBufferConfig.KEY, -1) == selected, "preference persisted");
            check((Boolean) get(controls, "restartNeeded"), "restart requested through owning change handler");
            controls = new TouchControls(context);
            check(option(controls).index() == selected, "saved choice survives controls recreation");
            check(AudioBufferConfig.targetQuanta(prefs.getInt(AudioBufferConfig.KEY, AudioBufferConfig.DEFAULT_INDEX))
                == targets[selected], "next launch maps saved choice to selected native target");
        }
        for (int bad : new int[] {-1, -100, 3, 200, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            prefs.edit().putInt(AudioBufferConfig.KEY, bad).apply();
            controls = new TouchControls(context);
            check(option(controls).index() == 0, "invalid saved value displays original-buffer fallback");
            check(AudioBufferConfig.targetQuanta(bad) == 6, "invalid saved value launches original buffer");
        }
        AdaptiveSettingsPanel.Option[] general = (AdaptiveSettingsPanel.Option[]) get(controls, "settings");
        check(general[general.length - 1].key().equals("lsfg_dll"), "DLL picker retains last-index contract");
        System.out.println("PASS: " + checks + " audio buffer setting assertions");
    }
}
