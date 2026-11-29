package com.protore.game;

/** Monotonic touch-only idle policy. Controller input and automatic mode changes never call touch(). */
final class TouchIdleFade {
    static final long FADE_MS = 180;
    private long lastTouchMs;
    private int seconds, fingers;

    TouchIdleFade(long now) { lastTouchMs = now; }

    void setSeconds(int value, long now) {
        value = Math.max(0, Math.min(5, value));
        if (seconds == value) return;
        seconds = value;
        lastTouchMs = now;
    }

    void touch(int remainingFingers, long now) {
        fingers = Math.max(0, remainingFingers);
        lastTouchMs = now;
    }

    void clearFingers() { fingers = 0; }

    float alpha(long now, boolean configuring) {
        if (seconds == 0 || fingers > 0 || configuring) return 1;
        long fadeElapsed = Math.max(0, now - lastTouchMs - seconds * 1000L);
        return 1 - Math.min(FADE_MS, fadeElapsed) / (float) FADE_MS;
    }

    long nextDelay(long now, boolean configuring) {
        if (seconds == 0 || fingers > 0 || configuring) return -1;
        long untilFade = lastTouchMs + seconds * 1000L - now;
        if (untilFade > 0) return untilFade;
        long untilHidden = untilFade + FADE_MS;
        return untilHidden > 0 ? Math.min(16, untilHidden) : -1;
    }
}
