package com.protore.game;

/** Independent, read-only hint observer. Its result must never be sent to AutoTouchMode. */
final class EngineGrabPrompt {
    static final int UNKNOWN = -1, HIDDEN = 0, GRAB = 1, SPECIAL = 2;
    private static final boolean linked;
    static {
        boolean loaded = false;
        try { System.loadLibrary("grab_prompt"); loaded = true; }
        catch (UnsatisfiedLinkError missing) {
            android.util.Log.w("protore", "Action prompt observer unavailable; existing touch modes retained");
        }
        linked = loaded;
    }
    private EngineGrabPrompt() {}
    static int read() { return linked ? nativeRead() : UNKNOWN; }
    private static native int nativeRead();
}
