package com.protore.game;

import android.view.KeyEvent;

import java.util.ArrayList;

/** Default Prototype PC controls, plus legacy key codes needed by saved v0.39 layouts. */
final class TouchKeyCatalog {
    static final int GAMEPLAY = 0, DIGITS = 1, FUNCTION = 2, DIRECTIONS = 3,
            MODIFIERS = 4, MENU = 5, MOUSE = 6;
    static final int LETTERS = GAMEPLAY;
    static final int PUNCTUATION = 7, NUMPAD = 8, OTHER = 9;
    static final int MOUSE_LEFT = -1, MOUSE_RIGHT = -2;
    static final String[] CATEGORY_LABELS = {
            "游戏操作", "数字键", "能力键", "方向键", "修饰键", "菜单键", "鼠标键"
    };

    private static final int LEGACY_LETTERS = 0, LEGACY_DIGITS = 1, LEGACY_FUNCTION = 2,
            LEGACY_DIRECTIONS = 3, LEGACY_PUNCTUATION = 4, LEGACY_NUMPAD = 5,
            LEGACY_MODIFIERS = 6, LEGACY_OTHER = 7;

    static final class Key {
        final int code, category;
        final String label;
        final boolean modifier;

        Key(int code, int category, String label, boolean modifier) {
            this.code = code;
            this.category = category;
            this.label = label;
            this.modifier = modifier;
        }
    }

    private static final Key[] ALL_KEYS = createAllKeys();
    private static final Key[] PICKER_KEYS = createPickerKeys();

    private TouchKeyCatalog() {}

    private static Key[] createAllKeys() {
        ArrayList<Key> keys = new ArrayList<>();
        for (int i = 0; i < 26; i++) keys.add(new Key(KeyEvent.KEYCODE_A + i, LEGACY_LETTERS,
                Character.toString((char) ('A' + i)), false));

        int[] digits = {KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3,
                KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7,
                KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_9};
        for (int i = 0; i < digits.length; i++)
            keys.add(new Key(digits[i], LEGACY_DIGITS, Integer.toString(i), false));

        for (int i = 0; i < 12; i++) keys.add(new Key(KeyEvent.KEYCODE_F1 + i, LEGACY_FUNCTION, "F" + (i + 1), false));

        add(keys, LEGACY_DIRECTIONS, false, KeyEvent.KEYCODE_DPAD_UP, "↑");
        add(keys, LEGACY_DIRECTIONS, false, KeyEvent.KEYCODE_DPAD_DOWN, "↓");
        add(keys, LEGACY_DIRECTIONS, false, KeyEvent.KEYCODE_DPAD_LEFT, "←");
        add(keys, LEGACY_DIRECTIONS, false, KeyEvent.KEYCODE_DPAD_RIGHT, "→");

        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_GRAVE, "`");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_MINUS, "-");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_EQUALS, "=");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_LEFT_BRACKET, "[");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_RIGHT_BRACKET, "]");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_BACKSLASH, "\\");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_SEMICOLON, ";");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_APOSTROPHE, "'");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_COMMA, ",");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_PERIOD, ".");
        add(keys, LEGACY_PUNCTUATION, false, KeyEvent.KEYCODE_SLASH, "/");

        int[] numpad = {KeyEvent.KEYCODE_NUMPAD_0, KeyEvent.KEYCODE_NUMPAD_1, KeyEvent.KEYCODE_NUMPAD_2,
                KeyEvent.KEYCODE_NUMPAD_3, KeyEvent.KEYCODE_NUMPAD_4, KeyEvent.KEYCODE_NUMPAD_5,
                KeyEvent.KEYCODE_NUMPAD_6, KeyEvent.KEYCODE_NUMPAD_7, KeyEvent.KEYCODE_NUMPAD_8,
                KeyEvent.KEYCODE_NUMPAD_9};
        for (int i = 0; i < numpad.length; i++)
            keys.add(new Key(numpad[i], LEGACY_NUMPAD, "Num" + i, false));
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_DIVIDE, "Num/");
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_MULTIPLY, "Num*");
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_SUBTRACT, "Num-");
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_ADD, "Num+");
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_DOT, "Num.");
        add(keys, LEGACY_NUMPAD, false, KeyEvent.KEYCODE_NUMPAD_ENTER, "Num↵");

        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_SHIFT_LEFT, "Shift");
        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_SHIFT_RIGHT, "ShiftR");
        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_CTRL_LEFT, "Ctrl");
        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_CTRL_RIGHT, "CtrlR");
        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_ALT_LEFT, "Alt");
        add(keys, LEGACY_MODIFIERS, true, KeyEvent.KEYCODE_ALT_RIGHT, "AltR");

        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_ESCAPE, "Esc");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_TAB, "Tab");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_ENTER, "Enter");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_SPACE, "Space");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_DEL, "Bksp");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_FORWARD_DEL, "Del");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_INSERT, "Ins");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_MOVE_HOME, "Home");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_MOVE_END, "End");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_PAGE_UP, "PgUp");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_PAGE_DOWN, "PgDn");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_CAPS_LOCK, "Caps");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_SCROLL_LOCK, "Scroll");
        add(keys, LEGACY_OTHER, false, KeyEvent.KEYCODE_BREAK, "Pause");
        add(keys, MOUSE, false, MOUSE_LEFT, "鼠标左键");
        add(keys, MOUSE, false, MOUSE_RIGHT, "鼠标右键");
        return keys.toArray(new Key[0]);
    }

    private static Key[] createPickerKeys() {
        ArrayList<Key> keys = new ArrayList<>();
        addPicker(keys, GAMEPLAY, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S,
                KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_Q,
                KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_GRAVE);
        addPicker(keys, DIGITS, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4);
        for (int i = 0; i < 11; i++) addPicker(keys, FUNCTION, KeyEvent.KEYCODE_F1 + i);
        addPicker(keys, DIRECTIONS, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT);
        addPicker(keys, MODIFIERS, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_ALT_LEFT);
        addPicker(keys, MENU, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_TAB);
        addPicker(keys, MOUSE, MOUSE_LEFT, MOUSE_RIGHT);
        return keys.toArray(new Key[0]);
    }

    private static void addPicker(ArrayList<Key> picker, int category, int... codes) {
        for (int code : codes) {
            for (Key key : ALL_KEYS) {
                if (key.code == code) {
                    picker.add(new Key(key.code, category, key.label, key.modifier));
                    break;
                }
            }
        }
    }

    private static void add(ArrayList<Key> keys, int category, boolean modifier, int code, String label) {
        keys.add(new Key(code, category, label, modifier));
    }

    static int categoryCount() { return CATEGORY_LABELS.length; }

    static Key[] inCategory(int category) {
        ArrayList<Key> result = new ArrayList<>();
        for (Key key : PICKER_KEYS) if (key.category == category) result.add(key);
        return result.toArray(new Key[0]);
    }

    static Key find(int code) {
        for (Key key : ALL_KEYS) if (key.code == code) return key;
        return null;
    }

    static boolean supports(int code) { return find(code) != null; }

    static int mouseButtonForCode(int code) {
        return code == MOUSE_LEFT ? 1 : code == MOUSE_RIGHT ? 2 : 0;
    }

    static String label(int code) {
        Key key = find(code);
        return key == null ? "?" : key.label;
    }

    static String chordLabel(int[] codes) {
        if (codes == null || codes.length == 0) return "?";
        int[] ordered = pressOrder(codes);
        StringBuilder label = new StringBuilder();
        for (int code : ordered) {
            if (label.length() > 0) label.append('+');
            label.append(label(code));
        }
        return label.toString();
    }

    /** Modifiers go down before the main key and come up in reverse order. */
    static int[] pressOrder(int[] codes) {
        int[] ordered = codes.clone();
        for (int i = 1; i < ordered.length; i++) {
            int value = ordered[i];
            Key key = find(value);
            int j = i;
            while (j > 0 && key != null && key.modifier && !isModifier(ordered[j - 1])) {
                ordered[j] = ordered[j - 1];
                j--;
            }
            ordered[j] = value;
        }
        return ordered;
    }

    private static boolean isModifier(int code) {
        Key key = find(code);
        return key != null && key.modifier;
    }

    static int[] parseCodes(String value, int max) {
        return parseCodes(value, max, false);
    }

    static int[] parseCodes(String value, int max, boolean allowRepeatedKeys) {
        if (value == null || value.isEmpty()) return new int[0];
        String[] parts = value.split(",", -1);
        if (parts.length == 0 || parts.length > max) return new int[0];
        int[] codes = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { codes[i] = Integer.parseInt(parts[i]); }
            catch (NumberFormatException invalid) { return new int[0]; }
            if (!supports(codes[i])) return new int[0];
            if (!allowRepeatedKeys)
                for (int j = 0; j < i; j++) if (codes[j] == codes[i]) return new int[0];
        }
        return codes;
    }

    static String encodeCodes(int[] codes) {
        if (codes == null || codes.length == 0) return "";
        StringBuilder result = new StringBuilder();
        for (int code : codes) {
            if (result.length() > 0) result.append(',');
            result.append(code);
        }
        return result.toString();
    }
}
