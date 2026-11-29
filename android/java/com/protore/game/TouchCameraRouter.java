package com.protore.game;

import java.util.LinkedHashMap;
import java.util.Map;

/** Owns only relative motion; TouchControls retains each finger's held key until up/cancel. */
final class TouchCameraRouter {
    static final int LOOK = 0, ACTION = 1, WHEEL = 2;

    interface Output {
        void move(float dx, float dy, boolean wheel);
    }

    private static final class Drag {
        final int kind;
        float x, y, originX, originY, dx, dy;
        boolean rebaseNext;

        Drag(int kind, float x, float y) {
            this.kind = kind;
            this.x = originX = x;
            this.y = originY = y;
        }

        void rebase() {
            originX = x;
            originY = y;
            dx = dy = 0;
        }
    }

    private final Map<Integer, Drag> drags = new LinkedHashMap<>();
    private int cameraOwner = -1, lookOwner = -1, wheelOwner = -1;

    void down(int pointer, float x, float y, int kind) {
        if (drags.containsKey(pointer)) throw new IllegalArgumentException("Pointer already tracked");
        drags.put(pointer, new Drag(kind, x, y));
        if (kind == WHEEL) {
            cameraOwner = -1;
            wheelOwner = pointer; // The last wheel opened receives selection motion.
            rebaseAll(false);
        } else if (kind == LOOK && lookOwner < 0) {
            // A dedicated camera finger wins from touch-down, including while it stays still.
            lookOwner = pointer;
            cameraOwner = -1;
            rebaseKind(ACTION, false);
        }
    }

    void up(int pointer) {
        drags.remove(pointer);
        if (pointer == wheelOwner) {
            wheelOwner = -1;
            for (Map.Entry<Integer, Drag> entry : drags.entrySet()) {
                if (entry.getValue().kind == WHEEL) wheelOwner = entry.getKey();
            }
            cameraOwner = -1;
            rebaseAll(true);
        } else if (pointer == lookOwner) {
            lookOwner = -1;
            for (Map.Entry<Integer, Drag> entry : drags.entrySet()) {
                if (entry.getValue().kind == LOOK) {
                    lookOwner = entry.getKey();
                    break;
                }
            }
            cameraOwner = -1;
            // Discard suppressed motion without disturbing a higher-priority selection wheel.
            rebaseKind(LOOK, true);
            rebaseKind(ACTION, true);
        } else if (pointer == cameraOwner) {
            cameraOwner = -1;
            rebaseAll(true);
        }
    }

    private void rebaseKind(int kind, boolean nextFrame) {
        for (Drag drag : drags.values()) {
            if (drag.kind != kind) continue;
            drag.rebase();
            drag.rebaseNext = nextFrame;
        }
    }

    private void rebaseAll(boolean nextFrame) {
        for (Drag drag : drags.values()) {
            drag.rebase();
            drag.rebaseNext = nextFrame;
        }
    }

    /** Feed every pointer in a MOVE before dispatch, so wheel priority is independent of Android pointer order. */
    void move(int[] pointers, float[] xs, float[] ys, int count, float buttonSlop,
            float cameraGain, float wheelGain, boolean invertY, Output output) {
        for (Drag drag : drags.values()) drag.dx = drag.dy = 0;
        for (int i = 0; i < count; i++) {
            Drag drag = drags.get(pointers[i]);
            if (drag == null) continue;
            drag.dx = xs[i] - drag.x;
            drag.dy = ys[i] - drag.y;
            drag.x = xs[i];
            drag.y = ys[i];
            if (drag.rebaseNext) {
                drag.rebase();
                drag.rebaseNext = false;
            }
        }

        if (wheelOwner >= 0) {
            Drag wheel = drags.get(wheelOwner);
            if (wheel.dx != 0 || wheel.dy != 0) output.move(wheel.dx * wheelGain, wheel.dy * wheelGain, true);
            for (Drag drag : drags.values()) {
                if (drag.kind != WHEEL) drag.rebase();
            }
            return;
        }

        if (lookOwner >= 0) {
            Drag look = drags.get(lookOwner);
            if (look.dx != 0 || look.dy != 0)
                output.move(look.dx * cameraGain, look.dy * cameraGain * (invertY ? -1 : 1), false);
            rebaseKind(ACTION, false);
            return;
        }

        if (cameraOwner >= 0) {
            Drag owner = drags.get(cameraOwner);
            if (owner.dx != 0 || owner.dy != 0)
                output.move(owner.dx * cameraGain, owner.dy * cameraGain * (invertY ? -1 : 1), false);
            return;
        }

        for (int i = 0; i < count; i++) {
            Drag drag = drags.get(pointers[i]);
            if (drag == null || drag.kind != ACTION || (drag.dx == 0 && drag.dy == 0)) continue;
            float distanceX = drag.x - drag.originX, distanceY = drag.y - drag.originY;
            if (distanceX * distanceX + distanceY * distanceY <= buttonSlop * buttonSlop)
                continue;
            cameraOwner = pointers[i];
            // A button starts at its current position after crossing the slop, never replaying the initial offset.
            drag.rebase();
            return;
        }
    }

    void clear() {
        drags.clear();
        cameraOwner = lookOwner = wheelOwner = -1;
    }
}
