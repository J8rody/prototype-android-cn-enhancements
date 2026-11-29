package com.protore.game;

/** Visual-only interpolation. Touch ownership and native input never depend on this state. */
final class ButtonPressAnimation {
    static final long DURATION_MS = 40;
    static final float PRESSED_SCALE = 1.08f;
    private float highlight, hold, fromHighlight, fromHold;
    private boolean targetHighlight, targetHold;
    private long startedAt = -1;

    void update(boolean highlighted, boolean held, long now) {
        advance(now);
        if (targetHighlight == highlighted && targetHold == held) return;
        fromHighlight = highlight;
        fromHold = hold;
        targetHighlight = highlighted;
        targetHold = held;
        startedAt = now;
    }

    private void advance(long now) {
        if (startedAt < 0) return;
        float progress = Math.max(0f, Math.min(1f, (now - startedAt) / (float) DURATION_MS));
        highlight = fromHighlight + ((targetHighlight ? 1f : 0f) - fromHighlight) * progress;
        hold = fromHold + ((targetHold ? 1f : 0f) - fromHold) * progress;
        if (progress >= 1f) startedAt = -1;
    }

    float highlight() { return highlight; }

    float scale() {
        float eased = hold * hold * (3f - 2f * hold);
        return 1f + (PRESSED_SCALE - 1f) * eased;
    }

    boolean isAnimating() { return startedAt >= 0; }

    void reset(boolean highlighted) {
        targetHighlight = highlighted;
        targetHold = false;
        highlight = fromHighlight = highlighted ? 1f : 0f;
        hold = fromHold = 0f;
        startedAt = -1;
    }
}
