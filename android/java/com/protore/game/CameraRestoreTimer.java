package com.protore.game;

/** One restore after the last manual camera movement; all times use the UI monotonic clock. */
final class CameraRestoreTimer {
    private boolean enabled;
    private int seconds = 3;
    private long deadline = -1;

    void configure(boolean enabled, int seconds) {
        seconds = Math.max(1, Math.min(5, seconds));
        if (this.enabled != enabled || this.seconds != seconds) cancel();
        this.enabled = enabled;
        this.seconds = seconds;
    }

    void moved(long now) {
        if (enabled) deadline = now + seconds * 1000L;
    }

    long nextDelay(long now) {
        return deadline < 0 ? -1 : Math.max(0, deadline - now);
    }

    boolean consume(long now) {
        if (deadline < 0 || now < deadline) return false;
        cancel();
        return true;
    }

    void cancel() { deadline = -1; }
}
