package com.protore.game;

/** Launch-time setting: change the paced mixer's queue target without changing its sample clock. */
final class AudioBufferConfig {
    static final String KEY = "audio_buffer_mode_v1";
    static final String ENV = "PROTORE_AUDIO_BUFFER_QUANTA";
    static final int DEFAULT_INDEX = 1;

    static int sanitizeIndex(int index) {
        return index >= 0 && index < 3 ? index : 0;
    }

    static int targetQuanta(int index) {
        switch (sanitizeIndex(index)) {
            case 1: return 4;
            case 2: return 3;
            default: return 6;
        }
    }

    private AudioBufferConfig() {}
}
