package com.protore.game;

/** Confirms engine transitions while retaining manual overrides and wheel selection. UI-thread owned. */
final class AutoTouchMode {
    private int stable = EngineUiMode.UNKNOWN, pending = EngineUiMode.UNKNOWN, samples;
    private int actionPromptSamples;
    private boolean manual;
    private long wheelCooldownUntil;

    int update(int mode, long now, boolean blocked) {
        if (!blocked && now >= wheelCooldownUntil && mode == EngineUiMode.ACTION_PROMPT) {
            pending = EngineUiMode.UNKNOWN;
            samples = 0;
            actionPromptSamples = Math.min(3, actionPromptSamples + 1);
            if (actionPromptSamples < 3 || manual) return EngineUiMode.UNKNOWN;
            stable = EngineUiMode.GAME;
            return stable;
        }
        actionPromptSamples = 0;
        if (blocked || now < wheelCooldownUntil || (mode != EngineUiMode.MENU && mode != EngineUiMode.GAME)) {
            pending = EngineUiMode.UNKNOWN;
            samples = 0;
            return EngineUiMode.UNKNOWN;
        }
        if (pending != mode) { pending = mode; samples = 1; }
        else samples = Math.min(2, samples + 1);
        if (samples < 2) return EngineUiMode.UNKNOWN;
        if (stable != mode) { stable = mode; manual = false; }
        return manual ? EngineUiMode.UNKNOWN : stable;
    }

    void manualOverride() { manual = true; }

    void wheelReleased(long now) {
        wheelCooldownUntil = now + 150;
        pending = EngineUiMode.UNKNOWN;
        samples = 0;
        actionPromptSamples = 0;
    }
}
