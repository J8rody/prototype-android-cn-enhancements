package com.protore.game;

/** Read-only JNI bridge to the engine's frontend and cursor flags, loaded alongside main. */
public final class EngineUiMode {
    public static final int UNKNOWN = -1, MENU = 0, GAME = 1, ACTION_PROMPT = 2;
    private EngineUiMode() {}
    public static native boolean isAvailable();
    public static native int readMode();
}
