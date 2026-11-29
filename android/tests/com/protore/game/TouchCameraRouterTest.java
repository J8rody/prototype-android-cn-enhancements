package com.protore.game;

import java.util.ArrayList;
import java.util.List;

public final class TouchCameraRouterTest {
    private static int checks;
    private static final class Move {
        final float x, y;
        final boolean wheel;
        Move(float x, float y, boolean wheel) { this.x = x; this.y = y; this.wheel = wheel; }
    }
    private static final class Fixture {
        final TouchCameraRouter router = new TouchCameraRouter();
        final List<Move> moves = new ArrayList<>();
        float slop = 5, cameraGain = 1.5f, wheelGain = 2.5f;
        boolean invert;
        void move(int[] ids, float[] x, float[] y) {
            router.move(ids, x, y, ids.length, slop, cameraGain, wheelGain, invert,
                    (dx, dy, wheel) -> moves.add(new Move(dx, dy, wheel)));
        }
        void move(int id, float x, float y) { move(new int[] {id}, new float[] {x}, new float[] {y}); }
        Move last() { return moves.get(moves.size() - 1); }
    }
    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError(name);
    }
    private static void delta(Move m, float x, float y, boolean wheel, String message) {
        check(Math.abs(m.x - x) < 0.001f && Math.abs(m.y - y) < 0.001f && m.wheel == wheel, message);
    }

    private static void thresholdAndSensitivity() {
        Fixture f = new Fixture();
        f.router.down(7, 100, 100, TouchCameraRouter.ACTION);
        f.move(7, 103, 104);
        check(f.moves.isEmpty(), "five-pixel movement stays inside deadzone");
        f.move(7, 106, 100);
        check(f.moves.isEmpty(), "crossing slop establishes current origin without jump");
        f.move(7, 110, 102);
        delta(f.last(), 6, 3, false, "held action moves by subsequent delta");
        f.invert = true;
        f.cameraGain = 3;
        f.move(7, 111, 104);
        delta(f.last(), 3, -6, false, "camera gain and invert-Y apply to action drag");
        f.move(7, 111, 104);
        check(f.moves.size() == 2, "stationary finger emits no relative movement");
        f.router.up(7);
        f.move(7, 500, 500);
        check(f.moves.size() == 2, "released finger cannot move camera");
    }

    private static void firstEffectiveOwnerAndHandoff() {
        Fixture f = new Fixture();
        f.router.down(20, 0, 0, TouchCameraRouter.ACTION);
        f.router.down(3, 100, 100, TouchCameraRouter.ACTION);
        f.move(new int[] {20, 3}, new float[] {1, 110}, new float[] {1, 100});
        check(f.moves.isEmpty(), "second pressed but first dragged finger can claim camera");
        f.move(new int[] {3, 20}, new float[] {114, 40}, new float[] {98, 30});
        delta(f.last(), 6, -3, false, "owner survives pointer-index reordering; deltas are not summed");
        f.move(new int[] {20, 3}, new float[] {100, 114}, new float[] {100, 98});
        check(f.moves.size() == 1, "moving only nonowner does not turn camera");
        f.router.up(3);
        f.move(20, 400, 400);
        check(f.moves.size() == 1, "handoff consumes stale offset");
        f.move(20, 407, 400);
        check(f.moves.size() == 1, "new owner starts without deadzone replay");
        f.move(20, 409, 404);
        delta(f.last(), 3, 6, false, "new owner produces fresh movement");
    }

    private static void freeLookAndInactiveRelease() {
        Fixture f = new Fixture();
        f.router.down(0, 0, 0, TouchCameraRouter.LOOK);
        f.router.down(8, 200, 100, TouchCameraRouter.ACTION);
        f.move(new int[] {0, 8}, new float[] {2, 200}, new float[] {3, 100});
        delta(f.last(), 3, 4.5f, false, "blank look has immediate motion without button deadzone");
        f.router.up(8);
        f.move(0, 4, 4);
        delta(f.last(), 3, 1.5f, false, "release of inactive pointer does not interrupt current owner");
        f.router.down(8, 200, 100, TouchCameraRouter.ACTION);
        f.router.up(0);
        f.move(8, 500, 500);
        check(f.moves.size() == 2, "action takeover is rebased after blank pointer up");
        f.router.clear();
        f.router.down(8, 0, 0, TouchCameraRouter.LOOK);
        f.move(8, 1, 1);
        delta(f.last(), 1.5f, 1.5f, false, "cancel clears all ownership and permits reused pointer ID");
    }

    private static void wheelsPreemptAndRestore() {
        Fixture f = new Fixture();
        f.invert = true;
        f.router.down(2, 100, 100, TouchCameraRouter.ACTION);
        f.move(2, 110, 100);
        f.move(2, 112, 100);
        f.router.down(9, 500, 500, TouchCameraRouter.WHEEL);
        f.wheelGain = 5;
        f.cameraGain = 9;
        f.move(new int[] {2, 9}, new float[] {200, 504}, new float[] {200, 502});
        delta(f.last(), 20, 10, true, "wheel preempts action, has independent gain and ignores invert-Y");
        f.move(new int[] {2, 9}, new float[] {400, 504}, new float[] {400, 502});
        check(f.moves.size() == 2, "background camera cannot move while stationary wheel is open");
        f.router.up(9);
        f.move(2, 600, 600);
        check(f.moves.size() == 2, "wheel exit discards previous camera position");
        f.move(2, 607, 600);
        f.move(2, 609, 603);
        delta(f.last(), 18, -27, false, "camera resumes after wheel with normal gain and inversion");
    }

    private static void multipleWheelsAndEmptyFrames() {
        Fixture f = new Fixture();
        f.router.down(1, 0, 0, TouchCameraRouter.WHEEL);
        f.router.down(4, 10, 10, TouchCameraRouter.WHEEL);
        f.move(new int[] {1, 4}, new float[] {100, 12}, new float[] {100, 14});
        delta(f.last(), 5, 10, true, "newest selection wheel gets exclusive motion");
        f.router.up(4);
        f.move(1, 200, 200);
        check(f.moves.size() == 1, "wheel-to-wheel handoff is rebased");
        f.move(1, 202, 201);
        delta(f.last(), 5, 2.5f, true, "surviving wheel resumes without jump");
        f.move(new int[0], new float[0], new float[0]);
        check(f.moves.size() == 2, "empty move packet cannot replay last delta");
        f.router.clear();
        f.move(1, 500, 500);
        check(f.moves.size() == 2, "clear removes wheel ownership and old pointers");
    }

    private static void blankTouchPreemptsActiveAction() {
        Fixture f = new Fixture();
        f.router.down(2, 100, 100, TouchCameraRouter.ACTION);
        f.move(2, 110, 100);
        f.move(2, 112, 102);
        delta(f.last(), 3, 3, false, "action camera is active before blank touch");
        f.router.down(9, 800, 400, TouchCameraRouter.LOOK);
        f.move(new int[] {2, 9}, new float[] {300, 800}, new float[] {200, 400});
        check(f.moves.size() == 1, "stationary blank touch immediately suppresses active action camera");
        f.move(new int[] {9, 2}, new float[] {804, 500}, new float[] {402, 300});
        delta(f.last(), 6, 3, false, "blank uses only its own delta regardless of pointer order");
        f.move(new int[] {2, 9}, new float[] {700, 804}, new float[] {500, 402});
        check(f.moves.size() == 2, "stationary blank owner retains priority after dragging");
        f.router.up(9);
        f.move(2, 900, 600);
        check(f.moves.size() == 2, "blank release discards suppressed and unreported action displacement");
        f.move(2, 903, 604);
        check(f.moves.size() == 2, "action must cross the fresh slop after blank release");
        f.move(2, 906, 600);
        check(f.moves.size() == 2, "fresh threshold crossing has no camera jump");
        f.move(2, 908, 602);
        delta(f.last(), 3, 3, false, "action resumes from its new origin");
    }

    private static void stationaryBlankBeforeAction() {
        Fixture f = new Fixture();
        f.router.down(9, 800, 400, TouchCameraRouter.LOOK);
        f.router.down(2, 100, 100, TouchCameraRouter.ACTION);
        f.move(new int[] {2, 9}, new float[] {120, 800}, new float[] {100, 400});
        f.move(new int[] {2, 9}, new float[] {140, 800}, new float[] {110, 400});
        check(f.moves.isEmpty(), "action cannot claim camera before blank owner's first movement");
        f.invert = true;
        f.move(new int[] {2, 9}, new float[] {200, 802}, new float[] {150, 404});
        delta(f.last(), 3, -6, false, "blank priority retains gain and vertical inversion");
        f.router.up(2);
        f.move(9, 804, 405);
        delta(f.last(), 3, -1.5f, false, "releasing suppressed action does not interrupt blank owner");
        f.move(new int[0], new float[0], new float[0]);
        check(f.moves.size() == 2, "empty frame does not replay blank motion");
    }

    private static void wheelAboveBlankAndAction() {
        Fixture f = new Fixture();
        f.router.down(2, 100, 100, TouchCameraRouter.ACTION);
        f.router.down(9, 800, 400, TouchCameraRouter.LOOK);
        f.router.down(4, 500, 500, TouchCameraRouter.WHEEL);
        f.move(new int[] {9, 2, 4}, new float[] {900, 300, 504}, new float[] {500, 200, 502});
        delta(f.last(), 10, 5, true, "wheel exclusively receives motion above blank and action");
        f.move(new int[] {2, 4, 9}, new float[] {500, 504, 1000}, new float[] {300, 502, 600});
        check(f.moves.size() == 1, "stationary wheel suppresses both camera sources");
        f.router.up(4);
        f.move(new int[] {2, 9}, new float[] {600, 1100}, new float[] {400, 700});
        check(f.moves.size() == 1, "wheel exit rebases existing blank owner");
        f.move(new int[] {2, 9}, new float[] {700, 1100}, new float[] {500, 700});
        check(f.moves.size() == 1, "blank owner still blocks action after wheel closes");
        f.move(new int[] {9, 2}, new float[] {1102, 800}, new float[] {703, 600});
        delta(f.last(), 3, 4.5f, false, "blank resumes after wheel with fresh movement");

        f.router.down(4, 500, 500, TouchCameraRouter.WHEEL);
        f.router.up(9);
        f.move(new int[] {4, 2}, new float[] {502, 900}, new float[] {501, 700});
        delta(f.last(), 5, 2.5f, true, "releasing background blank finger must not rebase active wheel");
        f.router.down(9, 800, 400, TouchCameraRouter.LOOK);
        f.move(new int[] {4, 9}, new float[] {504, 900}, new float[] {502, 500});
        delta(f.last(), 5, 2.5f, true, "new blank touch must not interrupt active wheel");
    }

    private static void multipleBlankOwnersAndCancel() {
        Fixture f = new Fixture();
        f.router.down(8, 500, 500, TouchCameraRouter.LOOK);
        f.router.down(9, 800, 400, TouchCameraRouter.LOOK);
        f.move(new int[] {9, 8}, new float[] {900, 502}, new float[] {450, 501});
        delta(f.last(), 3, 1.5f, false, "first blank owner stays exclusive for defensive multiple-look input");
        f.router.up(8);
        f.move(9, 1000, 500);
        check(f.moves.size() == 1, "surviving blank finger discards stale displacement");
        f.move(9, 1002, 501);
        delta(f.last(), 3, 1.5f, false, "surviving blank finger resumes with its own delta");
        f.router.clear();
        f.router.down(9, 100, 100, TouchCameraRouter.ACTION);
        f.move(9, 110, 100);
        f.move(9, 112, 102);
        delta(f.last(), 3, 3, false, "cancel clears blank ownership before pointer ID reuse");
    }

    public static void main(String[] args) {
        thresholdAndSensitivity();
        firstEffectiveOwnerAndHandoff();
        freeLookAndInactiveRelease();
        wheelsPreemptAndRestore();
        multipleWheelsAndEmptyFrames();
        blankTouchPreemptsActiveAction();
        stationaryBlankBeforeAction();
        wheelAboveBlankAndAction();
        multipleBlankOwnersAndCancel();
        System.out.println("PASS: " + checks + " camera gesture assertions (deadzone, ownership, handoff, wheels, gain, cancellation)");
    }
}
