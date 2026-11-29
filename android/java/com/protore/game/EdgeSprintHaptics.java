package com.protore.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

/** Game-state vibration and explicit strength previews share one device-output path. */
final class EdgeSprintHaptics {
    enum Result { REQUESTED, UNAVAILABLE, DENIED }
    private static final long MIN_INTERVAL_MS = 250;
    private static final long[] DURATION_MS = {20, 35, 50};
    private static final int[] AMPLITUDE = {80, 160, 255};
    private static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private final Vibrator vibrator;
    private final String backend;
    private final boolean acquisitionDenied;
    private boolean enabled, loggedRequest, warned;
    private int strength = 1;
    private long lastPulse = -1;

    EdgeSprintHaptics(Context context) {
        Vibrator selected = null;
        String path = "none";
        boolean denied = false;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager manager = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (manager != null) {
                    Vibrator candidate = manager.getDefaultVibrator();
                    if (candidate != null && candidate.hasVibrator()) { selected = candidate; path = "manager"; }
                }
            }
            if (selected == null) {
                Vibrator candidate = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
                if (candidate != null && candidate.hasVibrator()) { selected = candidate; path = "legacy"; }
            }
        } catch (SecurityException error) {
            denied = true;
            Log.w("protore", "Sprint haptic: system denied vibrator service discovery");
        }
        vibrator = selected;
        backend = path;
        acquisitionDenied = denied;
    }

    void configure(boolean enabled, int strength) {
        this.enabled = enabled;
        this.strength = Math.max(0, Math.min(2, strength));
    }

    void trigger(long now) {
        if (!enabled || lastPulse >= 0 && now - lastPulse < MIN_INTERVAL_MS) return;
        if (send(false) == Result.REQUESTED) lastPulse = now;
    }

    /** A deliberate test works with gameplay feedback off and may repeat the current choice. */
    Result preview() {
        return send(true);
    }

    private Result send(boolean preview) {
        try {
            if (vibrator == null || !vibrator.hasVibrator())
                return failed(acquisitionDenied ? Result.DENIED : Result.UNAVAILABLE);
            int amplitude = vibrator.hasAmplitudeControl() ? AMPLITUDE[strength] : VibrationEffect.DEFAULT_AMPLITUDE;
            VibrationEffect effect = VibrationEffect.createOneShot(DURATION_MS[strength], amplitude);
            // Let the service apply current game/media vibration policy. The deprecated
            // HAPTIC_FEEDBACK_ENABLED setting is not a hardware capability or game setting.
            if (Build.VERSION.SDK_INT >= 33)
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA));
            else vibrator.vibrate(effect, ATTRIBUTES);
            if (preview || !loggedRequest) {
                Log.i("protore", "Sprint haptic requested source=" + (preview ? "preview" : "edge")
                        + " api=" + Build.VERSION.SDK_INT + " backend=" + backend + " level=" + strength
                        + " duration_ms=" + DURATION_MS[strength] + " amplitude=" + amplitude);
                loggedRequest = true;
            }
            return Result.REQUESTED; // Android's API has no acknowledgement that the motor physically moved.
        } catch (SecurityException error) {
            return failed(Result.DENIED);
        }
    }

    private Result failed(Result result) {
        if (!warned) {
            Log.w("protore", "Sprint haptic unavailable: " + result + " api=" + Build.VERSION.SDK_INT + " backend=" + backend);
            warned = true;
        }
        return result;
    }
}
