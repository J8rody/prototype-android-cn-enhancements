package com.protore.game;

/** Separate from skipping the Android launcher page; used before SDL loads the game. */
final class StartupLogoConfig {
    static final String KEY = "ui_skip_intro_logos";
    static final String ENV = "PROTORE_SKIP_INTRO_LOGOS";
    static final int DEFAULT_INDEX = 0;

    static int sanitizeIndex(int index) { return index == 1 ? 1 : 0; }
    static String environmentValue(int index) { return sanitizeIndex(index) == 1 ? "1" : "0"; }
    private StartupLogoConfig() {}
}
