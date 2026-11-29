package com.protore.game;

import android.view.KeyEvent;
import java.util.ArrayList;

public final class TouchKeySequenceRunnerTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    private static final class Host implements TouchKeySequenceRunner.Host {
        final ArrayList<String> events = new ArrayList<>();
        Runnable pending;
        long delay;
        boolean accept = true;
        public void keyDown(int code) { events.add("down:" + code); }
        public void keyUp(int code) { events.add("up:" + code); }
        public boolean postDelayed(Runnable task, long delayMs) {
            delay = delayMs;
            if (!accept) return false;
            pending = task;
            return true;
        }
        public void removeCallbacks(Runnable task) { if (pending == task) pending = null; }
        void advance() { Runnable task = pending; pending = null; if (task != null) task.run(); }
    }

    public static void main(String[] args) {
        Host host = new Host();
        TouchKeySequenceRunner runner = new TouchKeySequenceRunner();
        check(runner.start(new int[] {KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_C}, host),
                "valid sequence starts");
        check(host.events.equals(java.util.Arrays.asList("down:" + KeyEvent.KEYCODE_A)), "first key starts immediately");
        check(host.delay == TouchKeySequenceRunner.KEY_DOWN_MS, "key-down dwell is bounded");
        host.advance();
        check(host.events.get(1).equals("up:" + KeyEvent.KEYCODE_A)
                && host.delay == TouchKeySequenceRunner.STEP_GAP_MS, "first key releases before the gap");
        host.advance();
        check(host.events.get(2).equals("down:" + KeyEvent.KEYCODE_B), "second key follows in order");
        host.advance();host.advance();host.advance();
        check(host.events.equals(java.util.Arrays.asList("down:" + KeyEvent.KEYCODE_A, "up:" + KeyEvent.KEYCODE_A,
                "down:" + KeyEvent.KEYCODE_B, "up:" + KeyEvent.KEYCODE_B, "down:" + KeyEvent.KEYCODE_C,
                "up:" + KeyEvent.KEYCODE_C)), "whole sequence sends balanced ordered input");
        check(!runner.isRunning(), "sequence finishes without stale state");

        Host cancelledHost = new Host();
        check(runner.start(new int[] {KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_Y}, cancelledHost), "cancellable sequence starts");
        runner.cancel();
        check(cancelledHost.events.equals(java.util.Arrays.asList("down:" + KeyEvent.KEYCODE_X,
                "up:" + KeyEvent.KEYCODE_X)) && cancelledHost.pending == null,
                "cancel releases held key and removes pending callbacks");
        Host rejectedHost = new Host();rejectedHost.accept = false;
        check(!runner.start(new int[] {KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_Y}, rejectedHost),
                "scheduler failure rejects sequence safely");
        check(rejectedHost.events.equals(java.util.Arrays.asList("down:" + KeyEvent.KEYCODE_X,
                "up:" + KeyEvent.KEYCODE_X)), "scheduler failure still releases the key");
        Host mouseHost = new Host();
        check(runner.start(new int[] {TouchKeyCatalog.MOUSE_LEFT, TouchKeyCatalog.MOUSE_RIGHT}, mouseHost),
                "mouse-button sequence starts");
        check(mouseHost.events.equals(java.util.Arrays.asList("down:" + TouchKeyCatalog.MOUSE_LEFT)),
                "negative mouse action code is held as the active sequence input");
        runner.cancel();
        check(mouseHost.events.equals(java.util.Arrays.asList("down:" + TouchKeyCatalog.MOUSE_LEFT,
                "up:" + TouchKeyCatalog.MOUSE_LEFT)), "cancelling mouse sequence releases its held action");
        check(!runner.start(new int[] {KeyEvent.KEYCODE_A}, new Host()), "one-key pseudo-sequence is rejected");
        check(!runner.start(new int[] {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_B}, new Host()),
                "unmapped key cannot enter a sequence");
        System.out.println("PASS: " + checks + " custom key sequence assertions (order, timing, cancellation, releases)");
    }
}
