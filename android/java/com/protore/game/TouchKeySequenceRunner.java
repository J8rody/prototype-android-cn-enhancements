package com.protore.game;

/** Runs a short key macro on the UI thread and always releases the current key when cancelled. */
final class TouchKeySequenceRunner {
    static final int MAX_STEPS = 12;
    static final long KEY_DOWN_MS = 90;
    static final long STEP_GAP_MS = 80;
    private static final int NO_HELD_INPUT = Integer.MIN_VALUE;

    interface Host {
        void keyDown(int keycode);
        void keyUp(int keycode);
        boolean postDelayed(Runnable task, long delayMs);
        void removeCallbacks(Runnable task);
    }

    private Host host;
    private int[] sequence;
    private int index;
    private int heldKey = NO_HELD_INPUT;
    private Runnable pending;

    boolean start(int[] keys, Host runnerHost) {
        cancel();
        if (keys == null || keys.length < 2 || keys.length > MAX_STEPS || runnerHost == null) return false;
        for (int key : keys) if (!TouchKeyCatalog.supports(key)) return false;
        host = runnerHost;
        sequence = keys.clone();
        index = 0;
        pressNext();
        return host != null;
    }

    boolean isRunning() { return host != null; }

    void cancel() {
        if (host == null) return;
        if (pending != null) host.removeCallbacks(pending);
        pending = null;
        if (heldKey != NO_HELD_INPUT) host.keyUp(heldKey);
        heldKey = NO_HELD_INPUT;
        sequence = null;
        index = 0;
        host = null;
    }

    private void pressNext() {
        if (host == null || sequence == null || index >= sequence.length) {
            finish();
            return;
        }
        heldKey = sequence[index];
        host.keyDown(heldKey);
        if (!schedule(this::releaseAndAdvance, KEY_DOWN_MS)) cancel();
    }

    private boolean schedule(Runnable action, long delayMs) {
        if (host == null) return false;
        Runnable task = new Runnable() {
            @Override public void run() {
                if (pending != this || host == null) return;
                pending = null;
                action.run();
            }
        };
        pending = task;
        if (host.postDelayed(task, delayMs)) return true;
        if (pending == task) pending = null;
        return false;
    }

    private void releaseAndAdvance() {
        if (host == null) return;
        if (heldKey != NO_HELD_INPUT) host.keyUp(heldKey);
        heldKey = NO_HELD_INPUT;
        index++;
        if (index >= sequence.length) {
            finish();
        } else if (!schedule(this::pressNext, STEP_GAP_MS)) {
            cancel();
        }
    }

    private void finish() {
        if (heldKey != NO_HELD_INPUT && host != null) host.keyUp(heldKey);
        heldKey = NO_HELD_INPUT;
        pending = null;
        sequence = null;
        index = 0;
        host = null;
    }
}
