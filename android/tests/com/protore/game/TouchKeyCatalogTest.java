package com.protore.game;

import android.view.KeyEvent;

public final class TouchKeyCatalogTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(TouchKeyCatalog.supports(KeyEvent.KEYCODE_W) && TouchKeyCatalog.supports(KeyEvent.KEYCODE_F11),
                "default gameplay and ability keys remain available");
        check(TouchKeyCatalog.supports(KeyEvent.KEYCODE_F12)
                && TouchKeyCatalog.supports(KeyEvent.KEYCODE_NUMPAD_ENTER)
                && TouchKeyCatalog.supports(KeyEvent.KEYCODE_INSERT), "legacy saved key codes remain readable");
        check(!selectable(KeyEvent.KEYCODE_B) && !selectable(KeyEvent.KEYCODE_F12)
                && !selectable(KeyEvent.KEYCODE_NUMPAD_ENTER) && !selectable(KeyEvent.KEYCODE_CTRL_LEFT),
                "unrelated keys are excluded from the new picker");
        check(selectable(TouchKeyCatalog.MOUSE_LEFT) && selectable(TouchKeyCatalog.MOUSE_RIGHT),
                "left and right mouse buttons are selectable");
        check(TouchKeyCatalog.mouseButtonForCode(TouchKeyCatalog.MOUSE_LEFT) == 1
                && TouchKeyCatalog.mouseButtonForCode(TouchKeyCatalog.MOUSE_RIGHT) == 2,
                "mouse action codes map to left/right input masks");
        for (int category = 0; category < TouchKeyCatalog.categoryCount(); category++)
            check(TouchKeyCatalog.inCategory(category).length <= 12,
                    "approved key categories fit a single selector page");
        check(!TouchKeyCatalog.supports(KeyEvent.KEYCODE_BUTTON_A), "unmapped gamepad key is rejected as keyboard input");
        int[] order = TouchKeyCatalog.pressOrder(new int[] {KeyEvent.KEYCODE_X,
                KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT});
        check(order[0] == KeyEvent.KEYCODE_CTRL_LEFT && order[1] == KeyEvent.KEYCODE_SHIFT_LEFT
                && order[2] == KeyEvent.KEYCODE_X, "chord presses modifiers before the main key");
        check(TouchKeyCatalog.chordLabel(order).equals("Ctrl+Shift+X"), "chord has a readable label");
        check(TouchKeyCatalog.parseCodes("113,59,52", 6).length == 3, "valid saved chord parses");
        check(TouchKeyCatalog.parseCodes("113,113", 6).length == 0, "duplicate chord keys are rejected");
        check(TouchKeyCatalog.parseCodes("29,29", 12, true).length == 2,
                "ordered sequences may intentionally repeat the same key");
        check(TouchKeyCatalog.parseCodes("-1,33", 6).length == 2,
                "mouse buttons and keyboard keys can be combined");
        check(TouchKeyCatalog.parseCodes("-1,-2", 12, true).length == 2,
                "mouse buttons are valid ordered sequence actions");
        check(TouchKeyCatalog.parseCodes("99999", 6).length == 0, "unsupported/corrupt saved key is rejected");
        System.out.println("PASS: " + checks + " custom key catalog assertions (default controls, mouse buttons, legacy layout compatibility)");
    }

    private static boolean selectable(int code) {
        for (int category = 0; category < TouchKeyCatalog.categoryCount(); category++)
            for (TouchKeyCatalog.Key key : TouchKeyCatalog.inCategory(category))
                if (key.code == code) return true;
        return false;
    }
}
