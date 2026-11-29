package com.protore.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.view.HapticFeedbackConstants;
import android.view.Display;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.net.Uri;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;
import android.widget.EditText;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * On-screen controls drawn over the game in the style of Prototype's interface (red rings and bracket corners).
 * Everything goes into SDL as real keyboard and mouse input, so the engine sees it both as window
 * messages and through DirectInput.
 *
 * Modes (button in the top-left corner):
 *  - menu: tap to click, swipe vertically to scroll, drag horizontally for sliders; plus Enter and Esc;
 *  - game: a stick on the left (WASD; optionally sprints at the rim), the action buttons in an arc around the
 *    big attack button under the right thumb, dragging anywhere else turns the camera.
 * The gear opens the settings panel; from there the layout editor lets the player drag every control to where
 * their thumbs rest. The performance overlay shows FPS, frame time and memory.
 */
public class TouchControls extends View implements InputManager.InputDeviceListener {
    // Performance counters and the frame limiter of the native host (main.cpp).
    static native float nativeFps();
    static native float nativeFrameMs();
    static native int nativeMemoryMiB();
    static native void nativeSetFpsLimit(int fps);
    static native float nativePresentedFps();
    static native String nativeCheckLsfgDll(String path);
    static native boolean nativeLsfgDllTested(String path);

    static final int REQUEST_LSFG_DLL = 4102;

    private static final int MOUSE_LEFT = 1, MOUSE_RIGHT = 2, MOUSE_MIDDLE = 4;
    private static final int RED = 0xffe0261e, RED_DIM = 0xff7a1410, INK = 0xff0b0b0b;
    private static final int INPUT_KEY = 0, INPUT_MOUSE = 1, INPUT_CHORD = 2, INPUT_SEQUENCE = 3;
    static final int DISPLAY_GAME = 0, DISPLAY_MENU = 1, DISPLAY_ALWAYS = 2;
    private static final int LEGACY_BASE_BUTTON_COUNT = 18, BASE_BUTTON_COUNT = 19, MAX_CUSTOM_BUTTONS = 12;

    /**
     * A round action button: a key (Android keycode) or a mouse button. Its default place is a dp offset from a corner
     * (right/bottom when the flags say so), scaled with the buttons so a cluster stays tight; the layout editor
     * replaces it with a position in fractions of the view.
     */
    private static final class Button {
        String label;
        String customName = "";
        final int keycode, mouseButton, inputMode;
        final int[] chordKeys, sequenceKeys;
        final boolean custom;
        final boolean sprintToggle;
        final TouchKeySequenceRunner sequenceRunner = new TouchKeySequenceRunner();
        final ButtonPressAnimation pressAnimation = new ButtonPressAnimation();
        final boolean fromRight, fromBottom;
        final float dx, dy, sizeDp;
        int displayMode;
        int customId = -1;
        float customX = -1, customY = -1;
        float size = 1;  // the layout editor's per-button size factor
        float opacityFactor = 1, hitScale = 1;
        boolean hidden, tapCancelled, removed;
        float downX, downY;
        boolean quickPower;  // the extra buttons: shown only with the "Extra buttons" setting
        // Selection wheels alone draw a tether. Action keys may drag the camera without drawing wheel visuals.
        final boolean wheel;
        final boolean cameraDrag;
        float fx, fy;
        float cx, cy, r;
        int pointer = -1;

        Button(String label, int keycode, int mouseButton, boolean fromRight, float dx, boolean fromBottom, float dy,
                float sizeDp, boolean gameOnly) {
            this.label = label;
            this.keycode = keycode;
            this.mouseButton = mouseButton;
            this.inputMode = mouseButton != 0 ? INPUT_MOUSE : INPUT_KEY;
            this.chordKeys = new int[0];
            this.sequenceKeys = new int[0];
            this.custom = false;
            this.sprintToggle = keycode == 0 && mouseButton == 0;
            this.fromRight = fromRight;
            this.dx = dx;
            this.fromBottom = fromBottom;
            this.dy = dy;
            this.sizeDp = sizeDp;
            this.displayMode = gameOnly ? DISPLAY_GAME : DISPLAY_ALWAYS;
            this.quickPower = keycode == KeyEvent.KEYCODE_F || keycode == KeyEvent.KEYCODE_1
                    || keycode == KeyEvent.KEYCODE_2 || keycode == KeyEvent.KEYCODE_3 || keycode == KeyEvent.KEYCODE_4
                    || keycode == KeyEvent.KEYCODE_DPAD_DOWN || keycode == KeyEvent.KEYCODE_F1
                    || keycode == KeyEvent.KEYCODE_F2;
            this.wheel = keycode == KeyEvent.KEYCODE_R || keycode == KeyEvent.KEYCODE_F;
            this.cameraDrag = mouseButton == MOUSE_LEFT || mouseButton == MOUSE_RIGHT
                    || keycode == KeyEvent.KEYCODE_E || keycode == KeyEvent.KEYCODE_SPACE
                    || keycode == KeyEvent.KEYCODE_SHIFT_LEFT || keycode == KeyEvent.KEYCODE_TAB;
        }

        Button(String label, int inputMode, int[] codes) {
            this.label = label;
            this.keycode = 0;
            this.mouseButton = 0;
            this.fromRight = false;
            this.fromBottom = false;
            this.dx = 0;
            this.dy = 0;
            this.sizeDp = 29;
            this.displayMode = DISPLAY_GAME;
            this.inputMode = inputMode;
            this.chordKeys = inputMode == INPUT_CHORD ? codes.clone() : new int[0];
            this.sequenceKeys = inputMode == INPUT_SEQUENCE ? codes.clone() : new int[0];
            this.custom = true;
            this.sprintToggle = false;
            this.quickPower = false;
            this.wheel = inputMode == INPUT_CHORD && codes.length == 1
                    && (codes[0] == KeyEvent.KEYCODE_R || codes[0] == KeyEvent.KEYCODE_F);
            this.cameraDrag = !wheel;
        }

        Button(int customId, int inputMode, int[] codes) {
            this(customId, inputMode, codes, DISPLAY_GAME);
        }

        Button(int customId, int inputMode, int[] codes, int displayMode) {
            this(customButtonLabel(customId, inputMode, codes), inputMode, codes);
            this.customId = customId;
            this.displayMode = displayMode;
        }

        boolean isSprintToggle() { return sprintToggle; }

        float hitDistance(float x, float y) {
            float dx = x - cx, dy = y - cy, radius = r * hitScale;
            return radius > 0 ? (dx * dx + dy * dy) / (radius * radius) : Float.MAX_VALUE;
        }

        boolean hit(float x, float y) {
            return hitDistance(x, y) <= 1.25f;
        }
    }

    // Right thumb: ATTACK in the corner, the inner arc (radius ~105 dp around it) for SPECIAL / GRAB / JUMP, the
    // outer arc (~190 dp) for the rarer TARGET and SPRINT. Menu keys, POWERS and DISGUISE along the top right edge,
    // the quick powers below them, clear of the health bar.
    private static Button[] defaultButtons() { return new Button[] {
        new Button("确认", KeyEvent.KEYCODE_ENTER, 0, true, 280, false, 33, 24, false),
        new Button("返回", KeyEvent.KEYCODE_ESCAPE, 0, true, 100, false, 33, 24, false),
        new Button("攻击", 0, MOUSE_LEFT, true, 78, true, 74, 46, true),
        new Button("特技", 0, MOUSE_RIGHT, true, 183, true, 62, 33, true),
        new Button("抓取", KeyEvent.KEYCODE_E, 0, true, 158, true, 150, 31, true),
        new Button("跳跃", KeyEvent.KEYCODE_SPACE, 0, true, 66, true, 180, 33, true),
        new Button("锁定", KeyEvent.KEYCODE_TAB, 0, true, 258, true, 140, 27, true),  // lock-on is Tab on PC
        new Button("冲刺", KeyEvent.KEYCODE_SHIFT_LEFT, 0, true, 168, true, 245, 27, true),
        new Button("能力", KeyEvent.KEYCODE_R, 0, true, 190, false, 33, 24, true),  // Power Select Menu: R
        // Extra buttons (PC keys from the game's Keyboard Setup): disguise powers menu, last attack, defense and
        // sensory power; then last disguise power, Web of Intrigue, take a disguise and back to Alex. Appended, so
        // the saved positions of the buttons above keep their indices.
        new Button("毁灭菜单", KeyEvent.KEYCODE_F, 0, true, 370, false, 33, 24, true),
        new Button("攻击技", KeyEvent.KEYCODE_1, 0, true, 280, false, 95, 22, true),
        new Button("防御", KeyEvent.KEYCODE_3, 0, true, 190, false, 95, 22, true),
        new Button("感知", KeyEvent.KEYCODE_4, 0, true, 100, false, 95, 22, true),
        new Button("毁灭技", KeyEvent.KEYCODE_2, 0, true, 370, false, 95, 22, true),
        new Button("记忆网", KeyEvent.KEYCODE_DPAD_DOWN, 0, true, 460, false, 33, 22, true),
        new Button("伪装", KeyEvent.KEYCODE_F1, 0, true, 460, false, 95, 22, true),
        new Button("默瑟", KeyEvent.KEYCODE_F2, 0, true, 550, false, 95, 22, true),
        // Append only: the first 17 layout indices belong to existing installations.
        new Button("边缘冲刺", 0, 0, false, 225, true, 226, 29, true),
        new Button("恢复视角", KeyEvent.KEYCODE_X, 0, true, 270, true, 245, 29, true),
    }; }

    private Button[] buttons = defaultButtons();
    // Keep the launcher control separate so existing game-button indices do not shift.
    private final Button settingsControl = new Button("启动器设置", 0, 0, true, 36, false, 34, 22, false);
    private AlertDialog renameDialog;

    // ---- settings ----
    private final SharedPreferences prefs;
    private final EdgeSprintHaptics sprintHaptics;
    private float opacity, scale;
    private boolean vibrate, showFps, hideWithPad, autoRun, invertY, powerButtons, fixedStick;
    private float camGain;
    private float wheelGain = 1, buttonSlopDp = 5;
    private float stickDeadzone = 0.3f, sprintThreshold = 0.95f;
    private boolean padConnected;
    private boolean hideModeButton, viewAttached;
    private final TouchIdleFade idleFade = new TouchIdleFade(SystemClock.uptimeMillis());

    private static final class Setting implements AdaptiveSettingsPanel.Option {
        final String label, key;     // key: preference name; engine settings also go to protore.ini
        final String[] names;
        final int[] values;
        final boolean engine;        // read by the engine at start: needs a restart
        final boolean restart;
        int index;

        Setting(String label, String key, String[] names, int[] values, boolean engine) {
            this(label, key, names, values, engine, engine);
        }

        Setting(String label, String key, String[] names, int[] values, boolean engine, boolean restart) {
            this.label = label;
            this.key = key;
            this.names = names;
            this.values = values;
            this.engine = engine;
            this.restart = restart;
        }

        int value() {
            return values[index];
        }
        public String key() { return key; }
        public String label() { return label; }
        public String[] choices() { return names; }
        public int index() { return index; }
        public boolean needsRestart() { return restart; }
    }

    private final Setting[] settings = {
        new Setting("分辨率", "render_height", new String[] {"540p", "720p", "900p", "1080p"},
                new int[] {540, 720, 900, 1080}, true),
        new Setting("纹理", "texture_skip_mips", new String[] {"完整", "一半", "四分之一"},
                new int[] {0, 1, 2}, true),
        new Setting("伽马值", "output_gamma", percentChoices(50, 300), percentValues(50, 300), true),
        new Setting("帧率上限", "fps_limit", new String[] {"关闭", "30", "45", "60"}, new int[] {0, 30, 45, 60},
                true, false),
        new Setting("省电模式", "battery_saver", new String[] {"关闭", "开启"}, new int[] {0, 1}, true),
        new Setting("显示帧率", "ui_fps", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("隐藏游戏/菜单按钮", "ui_hide_mode_button", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("跳过启动页面", SetupActivity.PREF_SKIP_LAUNCH,
                new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("按键自动隐藏", "ui_auto_hide_seconds", new String[] {"0 秒·关闭", "1 秒", "2 秒", "3 秒", "4 秒", "5 秒"},
                new int[] {0, 1, 2, 3, 4, 5}, false),
        new Setting("帧生成倍率", "lsfg_multiplier", new String[] {"关闭", "2 倍", "3 倍", "4 倍"},
                new int[] {0, 2, 3, 4}, false, true),
        new Setting("LSFG模式", "lsfg_performance", new String[] {"性能优先", "画质优先"},
                new int[] {1, 0}, false, true),
        new Setting("运动分辨率", "lsfg_flow", new String[] {"25%", "50%", "75%", "100%"},
                new int[] {25, 50, 75, 100}, false, true),
        new Setting("音频缓冲", AudioBufferConfig.KEY, new String[] {"原版缓冲", "较低延迟", "更低延迟（实验）"},
                new int[] {6, 4, 3}, false, true),
        new Setting("跳过开场 Logo", StartupLogoConfig.KEY, new String[] {"关闭", "开启"},
                new int[] {0, 1}, false, true),
        new Setting("Lossless.dll", "lsfg_dll", new String[] {"选择文件", "验证通过", "可用，版本未知"},
                new int[] {0, 1, 2}, false, true),
    };
    private static final int[] DEFAULTS = {1, 1, 50, 0, 0, 0, 0, 0, 0, 0, 0, 1,
            AudioBufferConfig.DEFAULT_INDEX, StartupLogoConfig.DEFAULT_INDEX, 0};
    // Preserve preference keys and value indices when moving a setting between pages.
    private final Setting[] touchSettings = {
        new Setting("全局不透明度", "ui_opacity", new String[] {"40%", "60%", "80%", "100%"},
                new int[] {40, 60, 80, 100}, false),
        new Setting("按钮大小", "ui_scale", new String[] {"80%", "100%", "120%", "140%"},
                new int[] {80, 100, 120, 140}, false),
        new Setting("触控振动", "ui_vibrate", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("手柄连接时隐藏", "ui_pad_hide", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("额外按钮", "ui_power_buttons", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("镜头速度", "ui_cam", new String[] {"50%", "75%", "100%", "150%", "200%"},
                new int[] {50, 75, 100, 150, 200}, false),
        new Setting("反转垂直视角", "ui_invert", new String[] {"关闭", "开启"}, new int[] {0, 1}, false),
        new Setting("动作键起拖距离", "ui_drag_slop", new String[] {"4 dp", "5 dp", "6 dp", "8 dp"},
                new int[] {4, 5, 6, 8}, false),
        new Setting("轮盘选择速度", "ui_wheel_gain", new String[] {"50%", "75%", "100%", "150%", "200%"},
                new int[] {50, 75, 100, 150, 200}, false),
        new Setting("摇杆模式", "ui_stick_mode", new String[] {"浮动", "固定"}, new int[] {0, 1}, false),
        new Setting("移动死区", "ui_stick_deadzone", new String[] {"10%", "20%", "30%", "40%"},
                new int[] {10, 20, 30, 40}, false),
        new Setting("冲刺触发距离", "ui_sprint_threshold_v2",
                new String[] {"50%", "60%", "70%", "80%", "90%", "95%", "100%", "125%", "150%", "175%", "200%"},
                new int[] {50, 60, 70, 80, 90, 95, 100, 125, 150, 175, 200}, false),
        new Setting("边缘冲刺震动", "ui_edge_sprint_haptic", new String[] {"关闭", "开启"},
                new int[] {0, 1}, false),
        new Setting("冲刺震动强度", "ui_edge_sprint_haptic_strength", new String[] {"弱", "中", "强"},
                new int[] {0, 1, 2}, false),
        new Setting("自动恢复视角", "ui_auto_camera_restore", new String[] {"关闭", "开启"},
                new int[] {0, 1}, false),
        new Setting("恢复等待时间", "ui_camera_restore_seconds", new String[] {"1 秒", "2 秒", "3 秒", "4 秒", "5 秒"},
                new int[] {1, 2, 3, 4, 5}, false),
    };
    private static final int[] TOUCH_DEFAULTS = {2, 1, 1, 0, 0, 2, 0, 1, 2, 0, 2, 5, 1, 1, 0, 2};
    private boolean panelOpen = false, restartNeeded = false;
    private final AdaptiveSettingsPanel settingsPanel;

    // ---- layout editor ----
    private boolean editing = false;
    private final RectF doneRect = new RectF(), resetRect = new RectF();
    private final RectF smallerRect = new RectF(), biggerRect = new RectF();
    private final RectF cancelEditRect = new RectF(), collapseRect = new RectF(), selectRect = new RectF(),
            slotRect = new RectF(), saveSlotRect = new RectF(), loadSlotRect = new RectF(),
            presetRect = new RectF(), applyPresetRect = new RectF(), opacityRect = new RectF(),
            visibilityRect = new RectF(), hitSizeRect = new RectF(), editorBounds = new RectF(),
            manageButtonsRect = new RectF(), deleteButtonRect = new RectF(), renameButtonRect = new RectF();
    private final RectF[] displayModeRects = {new RectF(), new RectF(), new RectF()};
    private final RectF managerBounds = new RectF(), managerBackRect = new RectF(), managerDeleteRect = new RectF(),
            managerAddRect = new RectF(), managerCategoryPrevRect = new RectF(), managerCategoryNextRect = new RectF(),
            managerModeChordRect = new RectF(), managerModeSequenceRect = new RectF(),
            managerPageNextRect = new RectF(), managerCommitRect = new RectF(), managerClearRect = new RectF(),
            managerUndoRect = new RectF(), managerRenameRect = new RectF();
    private final RectF[] managerKeyRects = new RectF[12], managerRestoreRects = new RectF[12];
    private boolean editorCollapsed;
    private boolean buttonManagerOpen, customKeyPickerOpen, managerIgnoreNextUp;
    private int layoutSlot, layoutPreset;
    private int managerPage, managerCategory, customInputMode = INPUT_CHORD;
    private final ArrayList<Integer> customKeyCodes = new ArrayList<>();
    private Button[] managerRestoreButtons = new Button[0];
    private final TouchKeySequenceRunner.Host keySequenceHost = new TouchKeySequenceRunner.Host() {
        public void keyDown(int keycode) { dispatchCustomInput(keycode, true); }
        public void keyUp(int keycode) { dispatchCustomInput(keycode, false); }
        public boolean postDelayed(Runnable task, long delayMs) { return TouchControls.this.postDelayed(task, delayMs); }
        public void removeCallbacks(Runnable task) { TouchControls.this.removeCallbacks(task); }
    };
    private static final String[] PRESET_NAMES = {"双指布局", "三指布局", "四指布局"};
    private String editorMessage = "";
    private Button selected;          // the button (or stick) the size buttons act on
    private boolean selectedStick;
    private float stickSize = 1;
    private float stickOpacity = 1, stickHitScale = 1;
    private boolean stickHidden;
    private Button dragButton;
    private boolean dragStick;
    private int dragPointer = -1;
    private float dragDx, dragDy;
    private float stickCustomX = -1, stickCustomY = -1;

    // ---- drawing ----
    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
            glow = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final PrototypeButtonPainter buttonPainter = new PrototypeButtonPainter();
    private boolean gameMode = false;
    private int actionPrompt = EngineGrabPrompt.HIDDEN, pendingActionPrompt = EngineGrabPrompt.HIDDEN;
    private int actionPromptSamples;
    private final AutoTouchMode autoTouchMode = new AutoTouchMode();
    private boolean windowFocused = true, modeReaderUnavailable, modeReaderChecked;
    private boolean systemBackEscapeDown;
    private static final long SYSTEM_BACK_PULSE_MS = 80;
    private final Runnable systemBackRelease = this::releaseSystemBackEscape;
    private boolean modePolling;
    private final RectF modeRect = new RectF(), gearRect = new RectF();
    private int modePointer = -1, gearPointer = -1;

    // stick
    private float stickHomeX, stickHomeY, stickX, stickY, stickR, knobX, knobY, stickTouchX, stickTouchY;
    private int stickPointer = -1;
    private final boolean[] dirDown = new boolean[4];  // W A S D
    private boolean stickRun, runButtonHeld, shiftDown;  // Shift comes from the rim of the stick or SPRINT
    private static final int[] DIR_KEYS = {KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_D};

    // camera / menu pointer
    private int lookPointer = -1;
    private float lookX, lookY, lastMouseX, lastMouseY;
    private static final int MENU_TOUCH_NONE = 0, MENU_TOUCH_PENDING = 1, MENU_TOUCH_SCROLL = 2, MENU_TOUCH_DRAG = 3;
    private int menuTouchPhase;
    private float menuDownX, menuDownY, menuLastY, menuWheelRest;
    private boolean menuMouseDown;
    private int mouseState = 0;
    private final Map<Integer, Button> pointerButton = new HashMap<>();
    private final TouchCameraRouter camera = new TouchCameraRouter();
    private final TouchCameraRouter.Output cameraOutput = (dx, dy, wheel) -> {
        if (!wheel && (dx != 0 || dy != 0)) recordCameraMovement();
        mouseMoveBy(dx, dy);
    };
    private final CameraRestoreTimer cameraRestoreTimer = new CameraRestoreTimer();
    private int manualRestoreHolds;
    private boolean autoRestoreKeyDown;
    private static final long CAMERA_RESTORE_PULSE_MS = 80;
    private final Runnable autoRestoreRelease = this::releaseAutoRestoreKey;
    private final Runnable cameraRestoreTick = () -> {
        if (!canAutoRestoreCamera()) {
            cancelCameraRestore();
        } else if (cameraRestoreTimer.consume(SystemClock.uptimeMillis())) {
            autoRestoreKeyDown = true;
            Log.i("protore", "camera restore: automatic X down");
            SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_X);
            if (!postDelayed(autoRestoreRelease, CAMERA_RESTORE_PULSE_MS)) releaseAutoRestoreKey();
        } else {
            scheduleCameraRestore();
        }
    };
    private int[] motionPointers = new int[10];
    private float[] motionX = new float[10], motionY = new float[10];

    public TouchControls(Context context) {
        super(context);
        for (int i = 0; i < managerKeyRects.length; i++) {
            managerKeyRects[i] = new RectF();
            managerRestoreRects[i] = new RectF();
        }
        sprintHaptics = new EdgeSprintHaptics(context);
        density = context.getResources().getDisplayMetrics().density;
        prefs = context.getSharedPreferences("controls", Context.MODE_PRIVATE);
        for (int i = 0; i < settings.length; i++) {
            Setting s = settings[i];
            int saved = prefs.getInt(s.key, DEFAULTS[i]);
            if (s.key.equals("output_gamma")) saved = migrateGammaPreference(prefs, DEFAULTS[i]);
            s.index = Math.max(0, Math.min(s.values.length - 1, saved));
            if (AudioBufferConfig.KEY.equals(s.key))
                s.index = AudioBufferConfig.sanitizeIndex(prefs.getInt(s.key, AudioBufferConfig.DEFAULT_INDEX));
            if (StartupLogoConfig.KEY.equals(s.key))
                s.index = StartupLogoConfig.sanitizeIndex(prefs.getInt(s.key, StartupLogoConfig.DEFAULT_INDEX));
        }
        for (int i = 0; i < touchSettings.length; i++) {
            Setting s = touchSettings[i];
            int saved = prefs.getInt(s.key, -1);
            if (saved == -1 && s.key.equals("ui_sprint_threshold_v2")) {
                // v0.5/v0.6 stored indices for 80/90/95/100; keep their meaning in the expanded range.
                saved = 3 + Math.max(0, Math.min(3, prefs.getInt("ui_sprint_threshold", 2)));
            }
            s.index = Math.max(0, Math.min(s.values.length - 1, saved == -1 ? TOUCH_DEFAULTS[i] : saved));
        }
        if (!getLsfgDllFile().isFile()) settings[settings.length - 1].index = 0;
        autoRun = prefs.getInt("ui_stick_run", 0) != 0;
        settingsPanel = new AdaptiveSettingsPanel(density, new AdaptiveSettingsPanel.Host() {
            public AdaptiveSettingsPanel.Option[] general() { return settings; }
            public AdaptiveSettingsPanel.Option[] touch() { return touchSettings; }
            public void change(AdaptiveSettingsPanel.Option option, int index) { changeSetting((Setting) option, index); }
            public void close() { panelOpen = false; }
            public void restart() { restartApp(); }
            public void editLayout() { startEditing(); }
            public void support() { SetupActivity.openSettingsSupport(getContext()); }
            public boolean restartNeeded() { return restartNeeded; }
            public String credit() { return SetupActivity.SETTINGS_CREDIT; }
        });
        loadLayout();
        applyUiSettings();
        CheatBridge.initialize();
        Typeface face = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        text.setTypeface(face);
        text.setTextAlign(Paint.Align.CENTER);
        text.setLetterSpacing(0.08f);
        edge.setStyle(Paint.Style.STROKE);
        glow.setStyle(Paint.Style.STROKE);
        glow.setMaskFilter(new BlurMaskFilter(6 * density, BlurMaskFilter.Blur.NORMAL));
        setHapticFeedbackEnabled(true);
        InputManager im = (InputManager) context.getSystemService(Context.INPUT_SERVICE);
        if (im != null) {
            im.registerInputDeviceListener(this, null);
            padConnected = findGamepad(im);
        }
        // Refresh the performance overlay twice a second.
        postDelayed(new Runnable() {
            @Override
            public void run() {
                if (showFps || (panelOpen && settingsPanel.category()==4)) invalidate();
                postDelayed(this, 500);
            }
        }, 500);
    }

    // Glowing shapes are rendered once into bitmaps (blur needs the software pipeline) and then only blitted.
    private final Map<String, Bitmap> cache = new HashMap<>();
    private final Paint blit = new Paint(Paint.FILTER_BITMAP_FLAG);

    private interface Painter {
        void paint(Canvas c, float cx, float cy);
    }

    private Bitmap cached(String key, float halfSize, Painter painter) {
        Bitmap b = cache.get(key);
        if (b == null) {
            int n = (int) Math.ceil(halfSize * 2);
            b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            float saved = opacity;
            opacity = 1f;  // opacity is applied when blitting
            painter.paint(c, n / 2f, n / 2f);
            opacity = saved;
            cache.put(key, b);
        }
        return b;
    }

    private void blitCentered(Canvas c, Bitmap b, float cx, float cy) {
        blit.setAlpha(Math.round(255 * opacity));
        c.drawBitmap(b, cx - b.getWidth() / 2f, cy - b.getHeight() / 2f, blit);
    }

    private void applyUiSettings() {
        cache.clear();
        opacity = setting("ui_opacity").value() / 100f;
        scale = setting("ui_scale").value() / 100f;
        vibrate = setting("ui_vibrate").value() != 0;
        showFps = setting("ui_fps").value() != 0;
        hideModeButton = setting("ui_hide_mode_button").value() != 0;
        idleFade.setSeconds(setting("ui_auto_hide_seconds").value(), SystemClock.uptimeMillis());
        scheduleIdleFade();
        hideWithPad = setting("ui_pad_hide").value() != 0;
        camGain = setting("ui_cam").value() / 100f;
        invertY = setting("ui_invert").value() != 0;
        powerButtons = setting("ui_power_buttons").value() != 0;
        buttonSlopDp = setting("ui_drag_slop").value();
        wheelGain = setting("ui_wheel_gain").value() / 100f;
        fixedStick = setting("ui_stick_mode").value() != 0;
        stickDeadzone = setting("ui_stick_deadzone").value() / 100f;
        sprintThreshold = setting("ui_sprint_threshold_v2").value() / 100f;
        sprintHaptics.configure(setting("ui_edge_sprint_haptic").value() != 0,
                setting("ui_edge_sprint_haptic_strength").value());
        cameraRestoreTimer.configure(setting("ui_auto_camera_restore").value() != 0,
                setting("ui_camera_restore_seconds").value());
        scheduleCameraRestore();
        layoutButtons(getWidth(), getHeight());
    }

    private Setting setting(String key) {
        for (Setting s : settings) if (s.key.equals(key)) return s;
        for (Setting s : touchSettings) if (s.key.equals(key)) return s;
        throw new IllegalArgumentException("Unknown setting: " + key);
    }

    private static float bounded(float value, float min, float max, float fallback) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    private void loadLayout() {
        readLayout("");
    }

    private void readLayout(String prefix) {
        buttonManagerOpen = false;
        customKeyPickerOpen = false;
        boolean legacy = !prefs.getString(prefix + "button_definitions", "").startsWith("4|");
        readButtonDefinitions(prefix);
        for (int i = 0; i < buttons.length; i++) {
            Button b = buttons[i];
            // v0.48 custom controls started at index 18, now occupied by the new default X key.
            int storedIndex = legacy && i >= LEGACY_BASE_BUTTON_COUNT ? i - 1 : i;
            if (legacy && i == LEGACY_BASE_BUTTON_COUNT) {
                b.customX = b.customY = -1;
                b.size = b.opacityFactor = b.hitScale = 1;
                b.hidden = false;
                continue;
            }
            b.customX = bounded(prefs.getFloat(prefix + "pos" + storedIndex + "x", -1), -1, 1, -1);
            b.customY = bounded(prefs.getFloat(prefix + "pos" + storedIndex + "y", -1), -1, 1, -1);
            if (b.customX < 0 || b.customY < 0) b.customX = b.customY = -1;
            b.size = bounded(prefs.getFloat(prefix + "size" + storedIndex, 1), 0.6f, 2, 1);
            b.opacityFactor = bounded(prefs.getFloat(prefix + "alpha" + storedIndex, 1), 0.2f, 1, 1);
            b.hitScale = bounded(prefs.getFloat(prefix + "hit" + storedIndex, 1), 0.75f, 1.5f, 1);
            b.hidden = prefs.getBoolean(prefix + "hidden" + storedIndex, false);
        }
        stickCustomX = bounded(prefs.getFloat(prefix + "stick_x", -1), -1, 1, -1);
        stickCustomY = bounded(prefs.getFloat(prefix + "stick_y", -1), -1, 1, -1);
        if (stickCustomX < 0 || stickCustomY < 0) stickCustomX = stickCustomY = -1;
        stickSize = bounded(prefs.getFloat(prefix + "stick_size", 1), 0.6f, 2, 1);
        stickOpacity = bounded(prefs.getFloat(prefix + "stick_alpha", 1), 0.2f, 1, 1);
        stickHitScale = bounded(prefs.getFloat(prefix + "stick_hit", 1), 0.75f, 1.5f, 1);
        stickHidden = prefs.getBoolean(prefix + "stick_hidden", false);
        settingsControl.customX = bounded(prefs.getFloat(prefix + "gear_x", -1), -1, 1, -1);
        settingsControl.customY = bounded(prefs.getFloat(prefix + "gear_y", -1), -1, 1, -1);
        if (settingsControl.customX < 0 || settingsControl.customY < 0) settingsControl.customX = settingsControl.customY = -1;
        settingsControl.size = bounded(prefs.getFloat(prefix + "gear_size", 1), 0.6f, 2, 1);
    }

    private void readButtonDefinitions(String prefix) {
        buttons = Arrays.copyOf(buttons, BASE_BUTTON_COUNT);
        for (int i = 0; i < BASE_BUTTON_COUNT; i++) buttons[i].removed = false;
        String stored = prefs.getString(prefix + "button_definitions", null);
        if (stored == null || stored.isEmpty()) return; // layouts saved before this feature keep their original buttons
        String[] fields = stored.split("\\|", -1);
        if (fields.length < 3 || !("1".equals(fields[0]) || "2".equals(fields[0])
                || "3".equals(fields[0]) || "4".equals(fields[0]))) return;
        int schemaVersion = Integer.parseInt(fields[0]);
        ArrayList<Button> custom = new ArrayList<>();
        long removedMask;
        try {
            removedMask = Long.parseLong(fields[1], 16);
            int count = Integer.parseInt(fields[2]);
            if (count < 0 || count > MAX_CUSTOM_BUTTONS || fields.length != count + 3) return;
            for (int i = 0; i < count; i++) {
                String[] definition = fields[i + 3].split(":", -1);
                int expectedParts = schemaVersion >= 3 ? 4 : schemaVersion == 2 ? 3 : 2;
                if (definition.length != expectedParts) return;
                int customId = schemaVersion >= 2 ? Integer.parseInt(definition[0]) : i + 1;
                int mode = Integer.parseInt(definition[schemaVersion >= 2 ? 1 : 0]);
                if (mode != INPUT_CHORD && mode != INPUT_SEQUENCE) return;
                int visibility = schemaVersion >= 3 ? Integer.parseInt(definition[2]) : DISPLAY_ALWAYS;
                if (visibility < DISPLAY_GAME || visibility > DISPLAY_ALWAYS) return;
                int codesIndex = schemaVersion >= 3 ? 3 : schemaVersion == 2 ? 2 : 1;
                int[] codes = TouchKeyCatalog.parseCodes(definition[codesIndex],
                        mode == INPUT_CHORD ? 6 : TouchKeySequenceRunner.MAX_STEPS, mode == INPUT_SEQUENCE);
                if (codes.length == 0 || mode == INPUT_CHORD && codes.length < 1
                        || mode == INPUT_SEQUENCE && codes.length < 2) return;
                if (customId <= 0 || customId > 100000) return;
                for (Button existing : custom) if (existing.customId == customId) return;
                Button button = new Button(customId, mode, codes, visibility);
                setCustomButtonName(button, prefs.getString(prefix + "custom_name_" + customId, ""));
                custom.add(button);
            }
        } catch (RuntimeException damaged) {
            // Ignore malformed saved button definitions and use the legacy default controls.
            return;
        }
        int storedBaseCount = schemaVersion >= 4 ? BASE_BUTTON_COUNT : LEGACY_BASE_BUTTON_COUNT;
        for (int i = 0; i < storedBaseCount; i++) buttons[i].removed = (removedMask & (1L << i)) != 0;
        for (Button button : custom) appendButton(button);
    }

    private String serializeButtonDefinitions() {
        long removedMask = 0;
        for (int i = 0; i < BASE_BUTTON_COUNT; i++) if (buttons[i].removed) removedMask |= 1L << i;
        StringBuilder result = new StringBuilder("4|").append(Long.toHexString(removedMask)).append('|');
        int count = 0;
        for (Button button : buttons) if (button.custom) count++;
        result.append(count);
        for (Button button : buttons) {
            if (!button.custom) continue;
            int[] codes = button.inputMode == INPUT_SEQUENCE ? button.sequenceKeys : button.chordKeys;
            result.append('|').append(button.customId).append(':').append(button.inputMode).append(':')
                    .append(button.displayMode).append(':')
                    .append(TouchKeyCatalog.encodeCodes(codes));
        }
        return result.toString();
    }

    private Button buttonNamed(String label) {
        for (Button button : buttons) if (label.equals(button.label)) return button;
        return null;
    }

    private int customButtonCount() {
        int count = 0;
        for (Button button : buttons) if (button.custom) count++;
        return count;
    }

    private int nextCustomButtonId() {
        int next = 1;
        for (Button button : buttons) if (button.custom) next = Math.max(next, button.customId + 1);
        return next;
    }

    private void appendButton(Button button) {
        buttons = Arrays.copyOf(buttons, buttons.length + 1);
        buttons[buttons.length - 1] = button;
    }

    private void removeButton(Button button) {
        int index = -1;
        for (int i = 0; i < buttons.length; i++) if (buttons[i] == button) { index = i; break; }
        if (index < 0) return;
        Button[] next = new Button[buttons.length - 1];
        System.arraycopy(buttons, 0, next, 0, index);
        System.arraycopy(buttons, index + 1, next, index, buttons.length - index - 1);
        buttons = next;
    }

    private static String customButtonLabel(int id, int mode, int[] codes) {
        if (mode == INPUT_SEQUENCE) {
            StringBuilder label = new StringBuilder();
            for (int code : codes) {
                if (label.length() > 0) label.append('→');
                label.append(compactButtonKeyLabel(code));
            }
            return label.length() <= 8 ? label.toString() : "序列" + id;
        }
        StringBuilder chord = new StringBuilder();
        for (int code : TouchKeyCatalog.pressOrder(codes)) {
            if (chord.length() > 0) chord.append('+');
            chord.append(compactButtonKeyLabel(code));
        }
        String label = chord.toString();
        return label.length() <= 10 ? label : "组合" + id;
    }

    private static String compactButtonKeyLabel(int code) {
        if (code == TouchKeyCatalog.MOUSE_LEFT) return "左键";
        if (code == TouchKeyCatalog.MOUSE_RIGHT) return "右键";
        return TouchKeyCatalog.label(code);
    }

    private static String describeButton(Button button) {
        if (button == null || !button.custom) return button == null ? "" : button.label;
        int[] keys = button.inputMode == INPUT_SEQUENCE ? button.sequenceKeys : button.chordKeys;
        String body = TouchKeyCatalog.chordLabel(keys);
        if (button.inputMode == INPUT_SEQUENCE) body = body.replace("+", "→");
        return (button.inputMode == INPUT_SEQUENCE ? "顺序：" : "同时：") + body;
    }

    private static String sanitizeCustomName(String value) {
        if (value == null) return "";
        StringBuilder cleaned = new StringBuilder();
        for (int at = 0, count = 0; at < value.length() && count < 12;) {
            int cp = value.codePointAt(at);
            at += Character.charCount(cp);
            if (Character.isISOControl(cp)) continue;
            cleaned.appendCodePoint(cp);
            count++;
        }
        return cleaned.toString().trim();
    }

    private static void setCustomButtonName(Button button, String value) {
        button.customName = sanitizeCustomName(value);
        int[] codes = button.inputMode == INPUT_SEQUENCE ? button.sequenceKeys : button.chordKeys;
        button.label = button.customName.isEmpty() ? customButtonLabel(button.customId, button.inputMode, codes)
                : button.customName;
    }

    private void renameCustomButton(Button button, String value) {
        if (button == null || !button.custom) return;
        setCustomButtonName(button, value);
        cache.clear();
        editorMessage = "名称：" + button.label + " · " + describeButton(button);
        invalidate();
    }

    private void showRenameDialog() {
        if (selected == null || !selected.custom) return;
        if (renameDialog != null) renameDialog.dismiss();
        final Button target = selected;
        final EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setHint("输入名称（最多12个字符）");
        input.setText(target.customName);
        input.setSelectAllOnFocus(true);
        renameDialog = new AlertDialog.Builder(getContext()).setTitle("自定义按键名称")
                .setMessage(describeButton(target) + "\n留空可恢复默认名称。编辑完成后点“完成”保存布局。")
                .setView(input)
                .setPositiveButton("确定", (dialog, which) -> renameCustomButton(target, input.getText().toString()))
                .setNegativeButton("取消", null).create();
        renameDialog.show();
        input.requestFocus();
        if (renameDialog.getWindow() != null) renameDialog.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                        | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private void addCustomButton(int inputMode, int[] codes) {
        if (customButtonCount() >= MAX_CUSTOM_BUTTONS) {
            editorMessage = "最多添加 " + MAX_CUSTOM_BUTTONS + " 个自定义按键";
            return;
        }
        int customId = nextCustomButtonId();
        for (Button existing : buttons) {
            if (!existing.custom || existing.inputMode != inputMode) continue;
            int[] existingCodes = inputMode == INPUT_SEQUENCE ? existing.sequenceKeys : existing.chordKeys;
            if (Arrays.equals(existingCodes, codes)) {
                editorMessage = "这个自定义按键已经存在";
                return;
            }
        }
        Button button = new Button(customId, inputMode, codes);
        button.customX = .82f;
        button.customY = .22f + (customId - 1) % 5 * .12f;
        appendButton(button);
        layoutButtons(getWidth(), getHeight());
        selected = button;
        selectedStick = false;
        editorMessage = "已添加 " + button.label + "，可拖到合适位置";
        cache.clear();
    }

    private void deleteSelectedButton() {
        if (selected == null || selectedStick || selected == settingsControl) return;
        Button removedButton = selected;
        removedButton.sequenceRunner.cancel();
        if (removedButton.pointer >= 0) release(removedButton);
        if (removedButton.custom) removeButton(removedButton);
        else removedButton.removed = true;
        selected = null;
        selectedStick = false;
        layoutButtons(getWidth(), getHeight());
        cache.clear();
        editorMessage = removedButton.custom ? "已删除自定义按键，可重新添加" : "已移除按键，可在按键管理中恢复";
    }

    private boolean customButtonCapacityAvailable() {
        if (customButtonCount() < MAX_CUSTOM_BUTTONS) return true;
        editorMessage = "最多添加 " + MAX_CUSTOM_BUTTONS + " 个自定义按键";
        return false;
    }

    private void saveLayout() {
        SharedPreferences.Editor ed = prefs.edit();
        writeLayout(ed, "");
        ed.apply();
    }

    private void writeLayout(SharedPreferences.Editor ed, String prefix) {
        ed.putString(prefix + "button_definitions", serializeButtonDefinitions());
        for (int i = 0; i < buttons.length; i++) {
            Button b = buttons[i];
            ed.putFloat(prefix + "size" + i, b.size).putFloat(prefix + "pos" + i + "x", b.customX)
                    .putFloat(prefix + "pos" + i + "y", b.customY).putFloat(prefix + "alpha" + i, b.opacityFactor)
                    .putFloat(prefix + "hit" + i, b.hitScale).putBoolean(prefix + "hidden" + i, b.hidden);
            if (b.custom) ed.putString(prefix + "custom_name_" + b.customId, b.customName);
        }
        ed.putFloat(prefix + "stick_size", stickSize).putFloat(prefix + "stick_x", stickCustomX)
                .putFloat(prefix + "stick_y", stickCustomY).putFloat(prefix + "stick_alpha", stickOpacity)
                .putFloat(prefix + "stick_hit", stickHitScale).putBoolean(prefix + "stick_hidden", stickHidden);
        ed.putFloat(prefix + "gear_x", settingsControl.customX).putFloat(prefix + "gear_y", settingsControl.customY)
                .putFloat(prefix + "gear_size", settingsControl.size);
    }

    private static String slotPrefix(int slot) {
        if (slot < 0 || slot >= 3) throw new IllegalArgumentException("Invalid layout slot");
        return "layout_slot_" + slot + "_";
    }

    private void saveLayoutSlot(int slot) {
        String prefix = slotPrefix(slot);
        SharedPreferences.Editor ed = prefs.edit();
        writeLayout(ed, prefix);
        ed.putBoolean(prefix + "saved", true);
        ed.apply();
        editorMessage = "已保存到布局 " + (slot + 1);
    }

    private boolean loadLayoutSlot(int slot) {
        String prefix = slotPrefix(slot);
        if (!prefs.getBoolean(prefix + "saved", false)) {
            editorMessage = "该布局尚未保存";
            return false;
        }
        releaseAll();
        readLayout(prefix);
        clearEditorSelection();
        layoutButtons(getWidth(), getHeight());
        editorMessage = "已读取布局 " + (slot + 1) + "，点完成保存";
        return true;
    }

    private void resetLayout() {
        for (int i = 0; i < buttons.length; i++) {
            Button b = buttons[i];
            b.customX = b.customY = -1;
            b.size = b.opacityFactor = b.hitScale = 1;
            b.hidden = false;
            b.removed = false;
            if (b.custom) b.displayMode = DISPLAY_GAME;
        }
        stickCustomX = stickCustomY = -1;
        stickSize = stickOpacity = stickHitScale = 1;
        stickHidden = false;
        settingsControl.customX = settingsControl.customY = -1;
        settingsControl.size = 1;
        int customIndex = 0;
        for (Button button : buttons) {
            if (!button.custom) continue;
            button.customX = .82f;
            button.customY = .22f + (customIndex++ % 5) * .12f;
        }
        clearEditorSelection();
        layoutButtons(getWidth(), getHeight());
        editorMessage = "已恢复默认布局，点完成保存";
    }

    private void clearEditorSelection() {
        selected = null;
        selectedStick = false;
        dragButton = null;
        dragStick = false;
        dragPointer = -1;
        cache.clear();
    }

    private void applyLayoutPreset(int preset) {
        if (preset < 0 || preset >= PRESET_NAMES.length) throw new IllegalArgumentException("Invalid layout preset");
        releaseAll();
        resetLayout();
        stickCustomX = 0.19f;
        stickCustomY = 0.79f;
        // Fractions are intentional: presets fit different aspect ratios; no preset is applied on upgrade.
        float[][] positions = preset == 0
                ? new float[][] {{.91f,.83f},{.81f,.87f},{.81f,.66f},{.92f,.61f},{.72f,.66f},{.78f,.46f}}
                : preset == 1
                ? new float[][] {{.91f,.24f},{.81f,.85f},{.81f,.64f},{.92f,.77f},{.72f,.64f},{.72f,.87f}}
                : new float[][] {{.91f,.24f},{.81f,.85f},{.81f,.64f},{.92f,.77f},{.70f,.24f},{.34f,.22f}};
        for (int i = 0; i < positions.length; i++) {
            buttons[i + 2].customX = positions[i][0];
            buttons[i + 2].customY = positions[i][1];
        }
        Button edgeSprint = buttonNamed("边缘冲刺");
        if (edgeSprint != null) {
            edgeSprint.customX = 0.19f;
            edgeSprint.customY = 0.57f;
        }
        layoutButtons(getWidth(), getHeight());
        editorMessage = "已应用" + PRESET_NAMES[preset] + "，点完成保存";
    }

    // ---- gamepads ----
    // A real controller has gamepad buttons and a stick (joystick axes). Phones list built-in devices that claim
    // SOURCE_GAMEPAD too (Xiaomi: fingerprint sensor, side keys), which used to hide the touch controls with no
    // controller anywhere; those have no joystick axes, and on Android 10+ they are not external.
    private static boolean findGamepad(InputManager im) {
        for (int id : im.getInputDeviceIds()) {
            InputDevice d = im.getInputDevice(id);
            if (d == null || d.isVirtual()) continue;
            int sources = d.getSources();
            if ((sources & InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
                    || (sources & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) continue;
            if (d.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_JOYSTICK) == null
                    || d.getMotionRange(MotionEvent.AXIS_Y, InputDevice.SOURCE_JOYSTICK) == null) continue;
            if (Build.VERSION.SDK_INT >= 29 && !d.isExternal()) continue;
            return true;
        }
        return false;
    }

    private void updatePads() {
        InputManager im = (InputManager) getContext().getSystemService(Context.INPUT_SERVICE);
        if (im != null) padConnected = findGamepad(im);
        if (controlsHidden()) releaseInputs();
        invalidate();
    }

    @Override public void onInputDeviceAdded(int id) { updatePads(); }
    @Override public void onInputDeviceRemoved(int id) { updatePads(); }
    @Override public void onInputDeviceChanged(int id) { updatePads(); }

    private boolean controlsHidden() {
        return hideWithPad && padConnected;
    }

    private float controlFadeAlpha(long now) {
        return idleFade.alpha(now, panelOpen || editing);
    }

    private final Runnable idleFadeTick = new Runnable() {
        @Override public void run() {
            if (!viewAttached || !windowFocused) return;
            invalidate();
            scheduleIdleFade();
        }
    };

    private void scheduleIdleFade() {
        removeCallbacks(idleFadeTick);
        if (!viewAttached || !windowFocused) return;
        long delay = idleFade.nextDelay(SystemClock.uptimeMillis(), panelOpen || editing);
        if (delay >= 0) postDelayed(idleFadeTick, delay);
    }

    private void recordTouchActivity(MotionEvent event) {
        int action = event.getActionMasked();
        int fingers;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) fingers = 0;
        else if (action == MotionEvent.ACTION_POINTER_UP) fingers = event.getPointerCount() - 1;
        else if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN
                || action == MotionEvent.ACTION_MOVE) fingers = event.getPointerCount();
        else return;
        idleFade.touch(fingers, SystemClock.uptimeMillis());
    }

    // ---- layout ----
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        layoutButtons(w, h);
        lastMouseX = w / 2f;
        lastMouseY = h / 2f;
    }

    private void layoutButtons(int w, int h) {
        final float u = density * scale;
        for (Button b : buttons) {
            b.r = b.sizeDp * u * b.size;
            if (b.customX >= 0) {
                b.cx = b.customX * w;
                b.cy = b.customY * h;
            } else {
                b.cx = b.fromRight ? w - b.dx * u : b.dx * u;
                b.cy = b.fromBottom ? h - b.dy * u : b.dy * u;
            }
        }
        stickR = 62 * u * stickSize;
        if (stickCustomX >= 0) {
            stickHomeX = stickCustomX * w;
            stickHomeY = stickCustomY * h;
        } else {
            stickHomeX = 225 * u;  // right of the minimap
            stickHomeY = h - 112 * u;
        }
        stickX = knobX = stickHomeX;
        stickY = knobY = stickHomeY;
        modeRect.set(14 * density, 14 * density, 110 * density, 52 * density);
        settingsControl.r = 22 * density * settingsControl.size;
        float gr = settingsControl.r;
        float gx = settingsControl.customX >= 0 ? settingsControl.customX * w : w - 36 * density;
        float gy = settingsControl.customY >= 0 ? settingsControl.customY * h : 34 * density;
        settingsControl.cx = bounded(gx, Math.min(gr, w / 2f), Math.max(gr, w - gr), w / 2f);
        settingsControl.cy = bounded(gy, Math.min(gr, h / 2f), Math.max(gr, h - gr), h / 2f);
        gearRect.set(settingsControl.cx - gr, settingsControl.cy - gr, settingsControl.cx + gr, settingsControl.cy + gr);
    }

    // ---- input to SDL ----
    private void key(int keycode, boolean down) {
        if (keycode == KeyEvent.KEYCODE_X) {
            boolean wasDown = manualRestoreHolds > 0 || autoRestoreKeyDown;
            manualRestoreHolds = Math.max(0, manualRestoreHolds + (down ? 1 : -1));
            if (down) cancelCameraRestore();
            boolean isDown = manualRestoreHolds > 0 || autoRestoreKeyDown;
            if (wasDown != isDown) {
                if (isDown) SDLActivity.onNativeKeyDown(keycode);
                else SDLActivity.onNativeKeyUp(keycode);
            }
            return;
        }
        if (down && keycode == KeyEvent.KEYCODE_ESCAPE) cancelCameraRestore();
        if (down) SDLActivity.onNativeKeyDown(keycode);
        else SDLActivity.onNativeKeyUp(keycode);
    }

    private boolean canAutoRestoreCamera() {
        if (!viewAttached || !windowFocused || !gameMode || panelOpen || editing || manualRestoreHolds > 0) return false;
        for (Button b : buttons) if (b.wheel && b.pointer >= 0) return false;
        return true;
    }

    private void recordCameraMovement() {
        releaseAutoRestoreKey();
        if (!canAutoRestoreCamera()) {
            cancelCameraRestore();
            return;
        }
        long now = SystemClock.uptimeMillis();
        boolean pending = cameraRestoreTimer.nextDelay(now) >= 0;
        cameraRestoreTimer.moved(now);
        if (!pending && cameraRestoreTimer.nextDelay(now) >= 0)
            Log.i("protore", "camera restore: armed, wait_ms=" + cameraRestoreTimer.nextDelay(now));
        scheduleCameraRestore();
    }

    private void recordCharacterMovement() {
        long now = SystemClock.uptimeMillis();
        // Starting to walk may arm an idle timer, but must not postpone camera input or repeat while held.
        if (!canAutoRestoreCamera() || autoRestoreKeyDown || cameraRestoreTimer.nextDelay(now) >= 0) return;
        cameraRestoreTimer.moved(now);
        if (cameraRestoreTimer.nextDelay(now) >= 0) {
            Log.i("protore", "camera restore: armed by character movement, wait_ms=" + cameraRestoreTimer.nextDelay(now));
            scheduleCameraRestore();
        }
    }

    private void scheduleCameraRestore() {
        removeCallbacks(cameraRestoreTick);
        if (!canAutoRestoreCamera()) {
            cancelCameraRestore();
            return;
        }
        long delay = cameraRestoreTimer.nextDelay(SystemClock.uptimeMillis());
        if (delay >= 0 && !postDelayed(cameraRestoreTick, delay)) cameraRestoreTimer.cancel();
    }

    private void releaseAutoRestoreKey() {
        removeCallbacks(autoRestoreRelease);
        if (!autoRestoreKeyDown) return;
        autoRestoreKeyDown = false;
        Log.i("protore", "camera restore: automatic X released, manual_holds=" + manualRestoreHolds);
        if (manualRestoreHolds == 0) SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_X);
    }

    private void cancelCameraRestore() {
        if (autoRestoreKeyDown || cameraRestoreTimer.nextDelay(SystemClock.uptimeMillis()) >= 0)
            Log.i("protore", "camera restore: cancelled, game=" + gameMode + " panel=" + panelOpen
                    + " editing=" + editing + " focused=" + windowFocused + " manual_holds=" + manualRestoreHolds);
        cameraRestoreTimer.cancel();
        removeCallbacks(cameraRestoreTick);
        releaseAutoRestoreKey();
    }

    private void dispatchCustomInput(int code, boolean down) {
        int mouseButton = TouchKeyCatalog.mouseButtonForCode(code);
        if (mouseButton != 0) mouseButton(mouseButton, down, lastMouseX, lastMouseY);
        else key(code, down);
    }

    private void pressButtonInput(Button button) {
        if (button.inputMode == INPUT_SEQUENCE) {
            button.sequenceRunner.start(button.sequenceKeys, keySequenceHost);
        } else if (button.inputMode == INPUT_CHORD) {
            for (int code : TouchKeyCatalog.pressOrder(button.chordKeys)) dispatchCustomInput(code, true);
        } else if (button.inputMode == INPUT_MOUSE) {
            mouseButton(button.mouseButton, true, lastMouseX, lastMouseY);
        } else if (button.keycode == KeyEvent.KEYCODE_SHIFT_LEFT) {
            setRun(stickRun, true);
        } else {
            key(button.keycode, true);
        }
    }

    private void releaseButtonInput(Button button) {
        if (button.inputMode == INPUT_SEQUENCE) return; // a tap starts the whole timed sequence
        if (button.inputMode == INPUT_CHORD) {
            int[] order = TouchKeyCatalog.pressOrder(button.chordKeys);
            for (int i = order.length - 1; i >= 0; i--) dispatchCustomInput(order[i], false);
        } else if (button.inputMode == INPUT_MOUSE) {
            mouseButton(button.mouseButton, false, lastMouseX, lastMouseY);
        } else if (button.keycode == KeyEvent.KEYCODE_SHIFT_LEFT) {
            setRun(stickRun, false);
        } else {
            key(button.keycode, false);
        }
    }

    void onSystemBack() {
        if (!windowFocused || systemBackEscapeDown) return;
        releaseInputs();
        if (editing) {
            // Same cancellation as the editor's Cancel button: restore the saved layout.
            loadLayout();
            layoutButtons(getWidth(), getHeight());
            editing = false;
            clearEditorSelection();
        } else if (panelOpen) {
            if (!settingsPanel.back()) panelOpen = false;
        } else {
            // Separate frames are needed: an immediate down/up can vanish before the engine polls keys.
            systemBackEscapeDown = true;
            key(KeyEvent.KEYCODE_ESCAPE, true);
            Log.i("protore", "system back: Esc down");
            if (!postDelayed(systemBackRelease, SYSTEM_BACK_PULSE_MS)) releaseSystemBackEscape();
        }
        scheduleIdleFade();
        invalidate();
    }

    private void releaseSystemBackEscape() {
        removeCallbacks(systemBackRelease);
        if (!systemBackEscapeDown) return;
        systemBackEscapeDown = false;
        key(KeyEvent.KEYCODE_ESCAPE, false);
        Log.i("protore", "system back: Esc up");
    }

    private void mouseButton(int bit, boolean down, float x, float y) {
        if (down) mouseState |= bit;
        else mouseState &= ~bit;
        int action = down ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP;
        if (gameMode) {
            // SDL sends a motion with every button: in game mode a zero relative one, as an absolute position would
            // jerk the camera (the cursor is wherever the relative camera drags left it)
            SDLActivity.onNativeMouse(mouseState, action, 0, 0, true);
            return;
        }
        lastMouseX = x;
        lastMouseY = y;
        SDLActivity.onNativeMouse(mouseState, action, x, y, false);
    }

    private void mouseMoveTo(float x, float y) {
        lastMouseX = x;
        lastMouseY = y;
        SDLActivity.onNativeMouse(mouseState, MotionEvent.ACTION_MOVE, x, y, false);
    }

    private void beginMenuTouch(float x, float y) {
        menuTouchPhase = MENU_TOUCH_PENDING;
        menuDownX = x; menuDownY = menuLastY = y;
        menuWheelRest = 0;
        menuMouseDown = false;
        // Hover first. Sending left-down here could activate a menu item before a swipe is recognized.
        mouseMoveTo(x, y);
    }

    private void moveMenuTouch(float x, float y) {
        if (menuTouchPhase == MENU_TOUCH_PENDING) {
            float dx = x - menuDownX, dy = y - menuDownY, slop = 8 * density;
            if (Math.max(Math.abs(dx), Math.abs(dy)) > slop) {
                if (Math.abs(dy) >= Math.abs(dx)) {
                    menuTouchPhase = MENU_TOUCH_SCROLL;
                    menuWheelRest = dy - Math.copySign(slop, dy);
                } else {
                    menuTouchPhase = MENU_TOUCH_DRAG;
                    // Do not claim/release a left button already held by a custom control.
                    if ((mouseState & MOUSE_LEFT) == 0) {
                        menuMouseDown = true;
                        mouseButton(MOUSE_LEFT, true, menuDownX, menuDownY);
                    }
                }
            }
        } else if (menuTouchPhase == MENU_TOUCH_SCROLL) {
            menuWheelRest += y - menuLastY;
        }
        menuLastY = y;
        if (menuTouchPhase == MENU_TOUCH_DRAG) {
            mouseMoveTo(x, y);
        } else if (menuTouchPhase == MENU_TOUCH_SCROLL) {
            float step = 32 * density;
            int notches = (int) (menuWheelRest / step);
            if (notches != 0) {
                menuWheelRest -= notches * step;
                // SDL uses x/y as wheel distances for ACTION_SCROLL, not screen coordinates.
                SDLActivity.onNativeMouse(0, MotionEvent.ACTION_SCROLL, 0, notches, false);
            }
        }
    }

    private void endMenuTouch(boolean cancelled, float x, float y) {
        if (!cancelled && menuTouchPhase != MENU_TOUCH_NONE) {
            moveMenuTouch(x, y);
            if (menuTouchPhase == MENU_TOUCH_PENDING && (mouseState & MOUSE_LEFT) == 0) {
                // Native input forwards both SDL GUI messages in order, even within one frame.
                mouseButton(MOUSE_LEFT, true, x, y);
                mouseButton(MOUSE_LEFT, false, x, y);
            }
        }
        if (menuMouseDown) mouseButton(MOUSE_LEFT, false, x, y);
        menuMouseDown = false;
        menuTouchPhase = MENU_TOUCH_NONE;
        menuWheelRest = 0;
    }

    private float moveRestX, moveRestY;  // SDL takes whole pixels: carry the fractions

    private void mouseMoveBy(float dx, float dy) {
        dx += moveRestX;
        dy += moveRestY;
        int ix = (int) dx, iy = (int) dy;
        moveRestX = dx - ix;
        moveRestY = dy - iy;
        if (ix != 0 || iy != 0) SDLActivity.onNativeMouse(mouseState, MotionEvent.ACTION_MOVE, ix, iy, true);
    }

    private void buzz() {
        if (vibrate) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void press(Button b, int pointer) {
        b.pointer = pointer;
        b.downX = b.fx;
        b.downY = b.fy;
        b.tapCancelled = false;
        pointerButton.put(pointer, b);
        buzz();
        if (b.isSprintToggle()) return;
        if (b.wheel) cancelCameraRestore();
        pressButtonInput(b);
        if (!isPromptButton(b) && (b.wheel || b.cameraDrag)) {
            camera.down(pointer, b.fx, b.fy, b.wheel ? TouchCameraRouter.WHEEL : TouchCameraRouter.ACTION);
            if (b.wheel) moveRestX = moveRestY = 0;
        }
    }

    private void release(Button b) {
        camera.up(b.pointer);
        if (b.wheel) {
            moveRestX = moveRestY = 0;
            autoTouchMode.wheelReleased(SystemClock.uptimeMillis());
        }
        pointerButton.remove(b.pointer);
        b.pointer = -1;
        if (b.isSprintToggle()) return;
        releaseButtonInput(b);
    }

    private void setRun(boolean fromStick, boolean fromButton) {
        stickRun = fromStick;
        runButtonHeld = fromButton;
        boolean want = stickRun || runButtonHeld;
        if (want != shiftDown) {
            shiftDown = want;
            key(KeyEvent.KEYCODE_SHIFT_LEFT, want);
        }
    }

    private void setEdgeSprint(boolean enabled) {
        autoRun = enabled;
        prefs.edit().putInt("ui_stick_run", enabled ? 1 : 0).apply();
        if (!enabled) setRun(false, runButtonHeld);
        else if (stickPointer >= 0) updateStick(stickTouchX, stickTouchY);
        cache.clear();
    }

    private boolean stickHit(float x, float y) {
        float dx = x - stickHomeX, dy = y - stickHomeY, radius = stickR * stickHitScale;
        return dx * dx + dy * dy <= radius * radius * 1.25f;
    }

    private void updateStick(float x, float y) {
        stickTouchX = x;
        stickTouchY = y;
        float dx = x - stickX, dy = y - stickY;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len > stickR) {
            dx *= stickR / len;
            dy *= stickR / len;
        }
        knobX = stickX + dx;
        knobY = stickY + dy;
        float dead = stickR * stickDeadzone;
        boolean held = stickPointer >= 0;
        boolean wasMoving = dirDown[0] || dirDown[1] || dirDown[2] || dirDown[3];
        boolean[] want = {held && dy < -dead, held && dx < -dead, held && dy > dead, held && dx > dead};
        for (int i = 0; i < 4; i++) {
            if (want[i] != dirDown[i]) {
                dirDown[i] = want[i];
                key(DIR_KEYS[i], want[i]);
            }
        }
        // Use raw finger travel, not the clamped knob: thresholds above 100% extend beyond the base.
        // A low threshold/release hysteresis must not hold Shift after movement has entered the deadzone.
        boolean moving = want[0] || want[1] || want[2] || want[3];
        boolean run = autoRun && held && moving
                && len >= stickR * (stickRun ? sprintThreshold - 0.1f : sprintThreshold);
        if (run != stickRun) {
            boolean startedByEdge = run && !runButtonHeld;
            setRun(run, runButtonHeld);
            if (startedByEdge) sprintHaptics.trigger(SystemClock.uptimeMillis());
        }
        if (moving && !wasMoving) recordCharacterMovement();
    }

    private void releaseStick() {
        stickPointer = -1;
        updateStick(stickX, stickY);
        stickX = knobX = stickHomeX;
        stickY = knobY = stickHomeY;
    }

    private void releaseAll() {
        cancelCameraRestore();
        releaseSystemBackEscape();
        for (Button b : buttons) b.sequenceRunner.cancel();
        for (Button b : buttons) if (b.pointer >= 0) release(b);
        if (stickPointer >= 0) releaseStick();
        setRun(false, false);
        endMenuTouch(true, lookX, lookY);
        lookPointer = -1;
        camera.clear();
        moveRestX = moveRestY = 0;
        for (Button b : buttons) b.pressAnimation.reset(b.isSprintToggle() && autoRun);
    }

    void releaseInputs() {
        releaseAll();
        modePointer = gearPointer = dragPointer = -1;
        dragButton = null;
        dragStick = false;
        invalidate();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        windowFocused = hasWindowFocus;
        if (!hasWindowFocus) {
            updateActionPrompt(EngineGrabPrompt.HIDDEN);
            settingsPanel.cancelGesture();
            idleFade.clearFingers();
            releaseInputs();
        }
        scheduleIdleFade();
    }

    private void setControlMode(boolean game) {
        if (gameMode == game) return;
        // Release using the OLD coordinate mode, especially a menu's absolute left mouse button.
        releaseInputs();
        gameMode = game;
        Log.i("protore", "touch mode applied: " + (game ? "game" : "menu"));
        invalidate();
    }

    void updateEngineMode(int mode, long now) {
        boolean blocked = panelOpen || editing || !windowFocused;
        for (Button b : buttons) blocked |= b.wheel && b.pointer >= 0;
        int next = autoTouchMode.update(mode, now, blocked);
        // setControlMode releases pending input only after the same transition is accepted by the UI.
        // A rejected single-frame MENU sample must not cancel restoration while gameplay stays active.
        if (next != EngineUiMode.UNKNOWN) setControlMode(next == EngineUiMode.GAME);
    }

    private boolean visible(Button b) {
        if (isPromptButton(b)) return true;
        if (b.removed) return false;
        if (editing) return true; // Hidden and extra buttons remain selectable in the editor.
        if (b.hidden) return false;
        if (b.quickPower && !powerButtons) return false;  // off by default: the screen was too busy
        boolean modeVisible = b.displayMode == DISPLAY_ALWAYS
                || gameMode && b.displayMode == DISPLAY_GAME
                || !gameMode && b.displayMode == DISPLAY_MENU;
        return !controlsHidden() && modeVisible;
    }

    private Button promptButton() {
        int index = actionPrompt == EngineGrabPrompt.GRAB ? 4 : actionPrompt == EngineGrabPrompt.SPECIAL ? 3 : -1;
        return index >= 0 && index < buttons.length ? buttons[index] : null;
    }

    // Reuse one original control without rewriting saved layout/visibility or changing the global mode.
    private boolean isPromptButton(Button b) {
        return b != null && b == promptButton() && !gameMode && !panelOpen && !editing && windowFocused
                && !controlsHidden() && !b.custom;
    }

    void updateActionPrompt(int signal) {
        Button previous = promptButton();
        boolean wasOverride = isPromptButton(previous);
        boolean blocked = panelOpen || editing || !windowFocused;
        if (!blocked && (signal == EngineGrabPrompt.GRAB || signal == EngineGrabPrompt.SPECIAL)) {
            if (pendingActionPrompt != signal) { pendingActionPrompt = signal; actionPromptSamples = 1; }
            else actionPromptSamples = Math.min(2, actionPromptSamples + 1);
        } else { pendingActionPrompt = EngineGrabPrompt.HIDDEN; actionPromptSamples = 0; }
        int next = actionPromptSamples >= 2 ? pendingActionPrompt : EngineGrabPrompt.HIDDEN;
        if (next == actionPrompt) return;
        actionPrompt = next;
        if (wasOverride && previous != promptButton() && previous.pointer >= 0) release(previous);
        // Cached artwork includes opacity, so a temporary tutorial reveal must not reuse an invisible bitmap.
        cache.clear();
        Log.i("protore", "action prompt: extra control=" + next + " game_mode=" + gameMode);
        invalidate();
    }

    private Button pickButton(float x, float y) {
        Button closest = null;
        float distance = 1.25f;
        for (Button b : buttons) {
            float candidate = b.hitDistance(x, y);
            if (visible(b) && candidate <= distance) {
                closest = b;
                distance = candidate;
            }
        }
        return closest;
    }

    // ---- layout editor ----
    private void startEditing() {
        releaseInputs();
        updateActionPrompt(EngineGrabPrompt.HIDDEN);
        panelOpen = false;
        editing = true;
        buttonManagerOpen = false;
        customKeyPickerOpen = false;
        editorCollapsed = compactEditor();
        editorMessage = editorCollapsed ? "选中按键后可调整属性" : "拖动按键和摇杆；可收起面板";
        clearEditorSelection();
    }

    private boolean compactEditor() {
        return Math.min(getWidth(), getHeight()) / Math.max(0.1f, density) < 560;
    }

    private void cycleEditorSelection() {
        if (selected == settingsControl) { selected = null; selectedStick = true; return; }
        if (selectedStick) {
            selectedStick = false;
            selected = null;
        }
        int start = -1;
        for (int i = 0; i < buttons.length; i++) if (buttons[i] == selected) { start = i; break; }
        for (int i = start + 1; i < buttons.length; i++) {
            Button candidate = buttons[i];
            if (!candidate.removed) {
                selected = candidate;
                return;
            }
        }
        selected = settingsControl;
        selectedStick = false;
    }

    private boolean editorTap(float x, float y) {
        if (!editorBounds.contains(x, y)) return false;
        if (manageButtonsRect.contains(x, y)) {
            openButtonManager();
        } else if (renameButtonRect.contains(x, y)) {
            showRenameDialog();
        } else if (deleteButtonRect.contains(x, y)) {
            deleteSelectedButton();
        } else if (doneRect.contains(x, y)) {
            saveLayout();
            editing = false;
            clearEditorSelection();
        } else if (cancelEditRect.contains(x, y)) {
            loadLayout();
            layoutButtons(getWidth(), getHeight());
            editing = false;
            clearEditorSelection();
        } else if (collapseRect.contains(x, y)) {
            editorCollapsed = !editorCollapsed;
        } else if (!editorCollapsed) {
            if (resetRect.contains(x, y)) resetLayout();
            else if (selectRect.contains(x, y)) cycleEditorSelection();
            else if (slotRect.contains(x, y)) layoutSlot = (layoutSlot + 1) % 3;
            else if (saveSlotRect.contains(x, y)) saveLayoutSlot(layoutSlot);
            else if (loadSlotRect.contains(x, y)) loadLayoutSlot(layoutSlot);
            else if (presetRect.contains(x, y)) layoutPreset = (layoutPreset + 1) % PRESET_NAMES.length;
            else if (applyPresetRect.contains(x, y)) applyLayoutPreset(layoutPreset);
            else if (selected != null || selectedStick) {
                if (smallerRect.contains(x, y) || biggerRect.contains(x, y)) {
                    float step = biggerRect.contains(x, y) ? 0.1f : -0.1f;
                    if (selected != null) selected.size = bounded(selected.size + step, 0.6f, 2, 1);
                    else stickSize = bounded(stickSize + step, 0.6f, 2, 1);
                    layoutButtons(getWidth(), getHeight());
                } else if (selected == settingsControl) {
                    // The persistent launcher entry only exposes position and size.
                } else if (opacityRect.contains(x, y)) {
                    float value = selected != null ? selected.opacityFactor : stickOpacity;
                    value = value >= 0.99f ? 0.2f : Math.round((value + 0.2f) * 5) / 5f;
                    if (selected != null) selected.opacityFactor = value;
                    else stickOpacity = value;
                } else if (visibilityRect.contains(x, y)) {
                    if (selected != null) selected.hidden = !selected.hidden;
                    else stickHidden = !stickHidden;
                } else if (hitSizeRect.contains(x, y)) {
                    float value = selected != null ? selected.hitScale : stickHitScale;
                    value = value >= 1.49f ? 0.75f : value + 0.25f;
                    if (selected != null) selected.hitScale = value;
                    else stickHitScale = value;
                } else if (selected != null && selected.custom) {
                    for (int mode = DISPLAY_GAME; mode <= DISPLAY_ALWAYS; mode++) {
                        if (displayModeRects[mode].contains(x, y)) {
                            selected.displayMode = mode;
                            break;
                        }
                    }
                }
                cache.clear();
            }
        }
        buzz();
        return true;
    }

    private void openButtonManager() {
        releaseInputs();
        buttonManagerOpen = true;
        managerIgnoreNextUp = true;
        customKeyPickerOpen = false;
        managerPage = 0;
        customKeyCodes.clear();
        refreshRestoreButtons();
    }

    private void refreshRestoreButtons() {
        ArrayList<Button> restore = new ArrayList<>();
        for (int i = 0; i < BASE_BUTTON_COUNT; i++) {
            Button button = buttons[i];
            if (button.removed) restore.add(button);
        }
        managerRestoreButtons = restore.toArray(new Button[0]);
    }

    private void managerTap(float x, float y) {
        if (!managerBounds.contains(x, y)) {
            buttonManagerOpen = false;
            customKeyPickerOpen = false;
            invalidate();
            return;
        }
        if (customKeyPickerOpen) {
            if (managerBackRect.contains(x, y)) {
                customKeyPickerOpen = false;
                managerPage = 0;
            } else if (managerCategoryPrevRect.contains(x, y)) {
                managerCategory = (managerCategory + TouchKeyCatalog.categoryCount() - 1)
                        % TouchKeyCatalog.categoryCount();
                managerPage = 0;
            } else if (managerCategoryNextRect.contains(x, y)) {
                managerCategory = (managerCategory + 1) % TouchKeyCatalog.categoryCount();
                managerPage = 0;
            } else if (managerModeChordRect.contains(x, y)) {
                customInputMode = INPUT_CHORD;
                customKeyCodes.clear();
            } else if (managerModeSequenceRect.contains(x, y)) {
                customInputMode = INPUT_SEQUENCE;
                customKeyCodes.clear();
            } else if (managerClearRect.contains(x, y)) {
                customKeyCodes.clear();
            } else if (managerUndoRect.contains(x, y)) {
                if (!customKeyCodes.isEmpty()) customKeyCodes.remove(customKeyCodes.size() - 1);
            } else if (managerCommitRect.contains(x, y)) {
                int minimum = customInputMode == INPUT_SEQUENCE ? 2 : 1;
                int[] codes = new int[customKeyCodes.size()];
                for (int i = 0; i < codes.length; i++) codes[i] = customKeyCodes.get(i);
                if (codes.length < minimum) {
                    editorMessage = customInputMode == INPUT_SEQUENCE ? "按顺序模式至少选两个按键" : "请先选择一个按键";
                } else if (!customButtonCapacityAvailable()) {
                } else {
                    addCustomButton(customInputMode, codes);
                    customKeyPickerOpen = false;
                    buttonManagerOpen = false;
                }
            } else {
                TouchKeyCatalog.Key[] keys = TouchKeyCatalog.inCategory(managerCategory);
                for (int i = 0; i < managerKeyRects.length; i++) {
                    if (!managerKeyRects[i].contains(x, y)) continue;
                    int index = i;
                    if (index >= keys.length) break;
                    TouchKeyCatalog.Key key = keys[index];
                    int limit = customInputMode == INPUT_CHORD ? 6 : TouchKeySequenceRunner.MAX_STEPS;
                    if (customInputMode == INPUT_CHORD && customKeyCodes.contains(key.code)) {
                        customKeyCodes.remove(Integer.valueOf(key.code));
                    } else if (customKeyCodes.size() < limit
                            && (customInputMode == INPUT_SEQUENCE || !customKeyCodes.contains(key.code))) {
                        customKeyCodes.add(key.code);
                    }
                    break;
                }
            }
        } else {
            if (managerBackRect.contains(x, y)) {
                buttonManagerOpen = false;
            } else if (managerAddRect.contains(x, y)) {
                if (!customButtonCapacityAvailable()) {
                    buttonManagerOpen = false;
                    invalidate();
                    return;
                }
                customKeyPickerOpen = true;
                managerCategory = TouchKeyCatalog.LETTERS;
                managerPage = 0;
                customInputMode = INPUT_CHORD;
                customKeyCodes.clear();
            } else if (managerRenameRect.contains(x, y)) {
                showRenameDialog();
            } else if (managerDeleteRect.contains(x, y)) {
                deleteSelectedButton();
                refreshRestoreButtons();
            } else if (managerPageNextRect.contains(x, y)) {
                int maxPage = Math.max(0, (managerRestoreButtons.length - 1) / managerRestoreRects.length);
                if (maxPage > 0) managerPage = managerPage >= maxPage ? 0 : managerPage + 1;
            } else {
                int start = managerPage * managerRestoreRects.length;
                for (int i = 0; i < managerRestoreRects.length; i++) {
                    if (!managerRestoreRects[i].contains(x, y)) continue;
                    int index = start + i;
                    if (index < managerRestoreButtons.length) {
                        Button button = managerRestoreButtons[index];
                        button.removed = false;
                        layoutButtons(getWidth(), getHeight());
                        selected = button;
                        selectedStick = false;
                        editorMessage = "已恢复 " + button.label;
                        refreshRestoreButtons();
                    }
                    break;
                }
            }
        }
        buzz();
        invalidate();
    }

    private void managerPill(Canvas canvas, RectF rect, String label, float x, float y,
            float width, float height, boolean active) {
        rect.set(x, y, x + width, y + height);
        drawPill(canvas, rect, label, active);
    }

    private void drawButtonManager(Canvas canvas) {
        float u = density;
        canvas.drawColor(0xdd000000);
        float margin = 8 * u;
        float width = Math.min(getWidth() - 2 * margin, 680 * u);
        float height = Math.min(getHeight() - 2 * margin, 430 * u);
        float left = (getWidth() - width) / 2f, top = (getHeight() - height) / 2f;
        managerBounds.set(left, top, left + width, top + height);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xf20b0b0b);
        canvas.drawRoundRect(managerBounds, 7 * u, 7 * u, fill);
        float pad = 7 * u, gap = 4 * u, cellH = 31 * u;
        float x = left + pad, y = top + pad, inner = width - 2 * pad;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(15 * u);
        text.setColor(0xffffd6d0);
        canvas.drawText(customKeyPickerOpen ? "添加自定义按键" : "按键管理", left + width / 2f,
                y + cellH * .67f, text);
        managerPill(canvas, managerBackRect, customKeyPickerOpen ? "返回" : "回布局",
                left + width - pad - 72 * u, y, 72 * u, cellH, false);
        y += cellH + gap;
        float footerY = top + height - pad - cellH;
        float gridBottom = footerY - gap;
        if (customKeyPickerOpen) {
            managerRenameRect.setEmpty();
            managerPage = 0;
            managerPageNextRect.setEmpty();
            managerPill(canvas, managerCategoryPrevRect, "‹", x, y, 36 * u, cellH, false);
            managerPill(canvas, managerCategoryNextRect, "›", x + inner - 36 * u, y, 36 * u, cellH, false);
            text.setTextSize(12 * u);
            text.setColor(0xffffd6d0);
            canvas.drawText(TouchKeyCatalog.CATEGORY_LABELS[managerCategory], left + width / 2f,
                    y + cellH * .66f, text);
            y += cellH + gap;
            float half = (inner - gap) / 2f;
            managerPill(canvas, managerModeChordRect, "同时按", x, y, half, cellH,
                    customInputMode == INPUT_CHORD);
            managerPill(canvas, managerModeSequenceRect, "按顺序", x + half + gap, y, half, cellH,
                    customInputMode == INPUT_SEQUENCE);
            y += cellH + gap;

            float gridTop = y, gridH = Math.max(0, gridBottom - y - 2 * cellH - 2 * gap);
            float tileGap = 4 * u, tileW = (inner - 3 * tileGap) / 4f;
            float tileH = Math.max(25 * u, (gridH - 2 * tileGap) / 3f);
            TouchKeyCatalog.Key[] keys = TouchKeyCatalog.inCategory(managerCategory);
            for (int i = 0; i < managerKeyRects.length; i++) {
                int row = i / 4, col = i % 4;
                float tx = x + col * (tileW + tileGap), ty = gridTop + row * (tileH + tileGap);
                RectF rect = managerKeyRects[i];
                rect.setEmpty();
                int index = i;
                if (index >= keys.length || ty + tileH > gridBottom - 2 * cellH - gap) continue;
                TouchKeyCatalog.Key key = keys[index];
                boolean chosen = customKeyCodes.contains(key.code);
                managerPill(canvas, rect, key.label, tx, ty, tileW, tileH, chosen);
            }
            float selectedY = gridBottom - 2 * cellH - gap;
            String chosen = customInputMode == INPUT_SEQUENCE ? "顺序：" : "组合：";
            if (customKeyCodes.isEmpty()) chosen += "点选按键";
            else {
                int[] codes = new int[customKeyCodes.size()];
                for (int i = 0; i < codes.length; i++) codes[i] = customKeyCodes.get(i);
                chosen += TouchKeyCatalog.chordLabel(codes);
            }
            text.setTextSize(11 * u);
            text.setColor(0xffffe0dc);
            canvas.drawText(chosen, left + width / 2f, selectedY + cellH * .65f, text);
            float footW = (inner - 2 * gap) / 3f;
            managerPill(canvas, managerClearRect, "清空", x, footerY, footW, cellH, false);
            managerPill(canvas, managerUndoRect, "撤销", x + footW + gap, footerY, footW, cellH, false);
            managerPill(canvas, managerCommitRect, "添加", x + 2 * (footW + gap), footerY, footW, cellH, true);
        } else {
            managerCategoryPrevRect.setEmpty();
            managerCategoryNextRect.setEmpty();
            int maxPage = Math.max(0, (managerRestoreButtons.length - 1) / managerRestoreRects.length);
            managerPage = Math.min(managerPage, maxPage);
            managerPageNextRect.setEmpty();
            boolean rename = selected != null && selected.custom;
            boolean removable = selected != null && selected != settingsControl;
            float cell = (inner - (rename ? 2 : 1) * gap) / (rename ? 3f : 2f);
            managerPill(canvas, managerDeleteRect, removable ? "删除所选" : "未选动作键",
                    x, y, cell, cellH, removable);
            if (rename) managerPill(canvas, managerRenameRect, "重命名", x + cell + gap, y, cell, cellH, false);
            else managerRenameRect.setEmpty();
            managerPill(canvas, managerAddRect, "添加自定义", x + (rename ? 2 : 1) * (cell + gap), y, cell, cellH, true);
            y += cellH + gap;
            float tileGap = 4 * u, tileW = (inner - 3 * tileGap) / 4f;
            float available = Math.max(cellH, gridBottom - y - cellH - gap);
            float tileH = Math.max(25 * u, (available - 2 * tileGap) / 3f);
            int start = managerPage * managerRestoreRects.length;
            for (int i = 0; i < managerRestoreRects.length; i++) {
                int row = i / 4, col = i % 4;
                float tx = x + col * (tileW + tileGap), ty = y + row * (tileH + tileGap);
                managerRestoreRects[i].setEmpty();
                int index = start + i;
                if (index >= managerRestoreButtons.length || ty + tileH > gridBottom - cellH - gap) continue;
                Button button = managerRestoreButtons[index];
                managerPill(canvas, managerRestoreRects[i], "+ " + button.label, tx, ty, tileW, tileH, false);
            }
            if (maxPage > 0) {
                String pageAction = managerPage < maxPage ? "下一页" : "回第一页";
                managerPill(canvas, managerPageNextRect, pageAction, x + inner - 88 * u,
                        footerY, 88 * u, cellH, false);
            }
        }
    }

    private void editTouch(MotionEvent e, int action, int id, float x, float y) {
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (dragPointer >= 0) break;
                if (editorTap(x, y)) break;
                dragButton = gearRect.contains(x, y) ? settingsControl : pickButton(x, y);
                if (dragButton != null) {
                    dragDx = dragButton.cx - x;
                    dragDy = dragButton.cy - y;
                }
                if (dragButton == null) {
                    if (stickHit(x, y)) {
                        dragStick = true;
                        dragDx = stickHomeX - x;
                        dragDy = stickHomeY - y;
                    }
                }
                if (dragButton != null || dragStick) {
                    dragPointer = id;
                    selected = dragButton;
                    selectedStick = dragStick;
            if (selected != null) editorMessage = describeButton(selected);
                    buzz();
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                int i = e.findPointerIndex(dragPointer);
                if (i < 0) break;
                float w = getWidth(), h = getHeight();
                float margin = (dragButton != null ? dragButton.r : stickR) + 4 * density;
                float nx = bounded(e.getX(i) + dragDx, Math.min(margin, w / 2), Math.max(w - margin, w / 2), w / 2);
                float ny = bounded(e.getY(i) + dragDy, Math.min(margin, h / 2), Math.max(h - margin, h / 2), h / 2);
                if (dragButton != null) {
                    dragButton.cx = nx;
                    dragButton.cy = ny;
                    dragButton.customX = nx / w;
                    dragButton.customY = ny / h;
                    if (dragButton == settingsControl) gearRect.set(nx - dragButton.r, ny - dragButton.r,
                            nx + dragButton.r, ny + dragButton.r);
                } else if (dragStick) {
                    stickHomeX = stickX = knobX = nx;
                    stickHomeY = stickY = knobY = ny;
                    stickCustomX = nx / w;
                    stickCustomY = ny / h;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (action == MotionEvent.ACTION_CANCEL || id == dragPointer) {
                    dragPointer = -1;
                    dragButton = null;
                    dragStick = false;
                }
                break;
            default:
                break;
        }
    }

    // ---- touch ----
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        recordTouchActivity(e);
        int action = e.getActionMasked();
        int index = e.getActionIndex();
        int id = e.getPointerId(index);
        float x = e.getX(index), y = e.getY(index);
        if (panelOpen) {
            settingsPanel.touch(e);
            scheduleIdleFade();
            invalidate();
            return true;
        }
        if (editing) {
            if (buttonManagerOpen && action == MotionEvent.ACTION_UP && managerIgnoreNextUp) managerIgnoreNextUp = false;
            else if (buttonManagerOpen && action == MotionEvent.ACTION_UP) managerTap(x, y);
            else if (!buttonManagerOpen) editTouch(e, action, id, x, y);
            scheduleIdleFade();
            invalidate();
            return true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (gearRect.contains(x, y)) {
                    gearPointer = id;
                    break;
                }
                if (!hideModeButton && !controlsHidden() && modeRect.contains(x, y)) {
                    modePointer = id;
                    break;
                }
                Button hit = pickButton(x, y);
                if (hit != null) {
                    if (hit.pointer >= 0) break; // A second finger on a held/disabled button cannot become a look drag.
                    hit.fx = x;
                    hit.fy = y;
                    press(hit, id);
                } else if (gameMode && !controlsHidden() && stickPointer < 0
                        && (fixedStick ? stickHit(x, y) : x < getWidth() * 0.4f && y > getHeight() * 0.35f)) {
                    stickPointer = id;
                    stickX = fixedStick ? stickHomeX : x;
                    stickY = fixedStick ? stickHomeY : y;
                    updateStick(x, y);
                } else if (lookPointer < 0) {
                    lookPointer = id;
                    lookX = x;
                    lookY = y;
                    if (gameMode) {
                        camera.down(id, x, y, TouchCameraRouter.LOOK);
                    } else {
                        beginMenuTouch(x, y);
                    }
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                int count = e.getPointerCount();
                if (count > motionPointers.length) {
                    motionPointers = new int[count];
                    motionX = new float[count];
                    motionY = new float[count];
                }
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int pid = e.getPointerId(i);
                    float px = e.getX(i), py = e.getY(i);
                    Button held = pointerButton.get(pid);
                    motionPointers[i] = pid;
                    motionX[i] = px;
                    motionY[i] = py;
                    if (held != null) {
                        held.fx = px;
                        held.fy = py;
                        float dx = px - held.downX, dy = py - held.downY;
                        if (dx * dx + dy * dy > 144 * density * density) held.tapCancelled = true;
                    } else if (pid == stickPointer) {
                        updateStick(px, py);
                    } else if (pid == lookPointer) {
                        if (!gameMode) moveMenuTouch(px, py);
                        lookX = px;
                        lookY = py;
                    }
                }
                if (gameMode) camera.move(motionPointers, motionX, motionY, count, buttonSlopDp * density,
                        1.5f * camGain, 2.5f * wheelGain, invertY, cameraOutput);
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (id == gearPointer) {
                    gearPointer = -1;
                    if (gearRect.contains(x, y)) {
                        releaseAll();
                        panelOpen = true;
                        updateActionPrompt(EngineGrabPrompt.HIDDEN);
                        buzz();
                    }
                } else if (id == modePointer) {
                    modePointer = -1;
                    if (!hideModeButton && modeRect.contains(x, y)) {
                        autoTouchMode.manualOverride();
                        setControlMode(!gameMode);
                        buzz();
                    }
                } else if (pointerButton.containsKey(id)) {
                    Button b = pointerButton.get(id);
                    float dx = x - b.downX, dy = y - b.downY;
                    if (b.isSprintToggle() && !b.tapCancelled && dx * dx + dy * dy <= 144 * density * density
                            && b.hit(x, y)) setEdgeSprint(!autoRun);
                    release(b);
                } else if (id == stickPointer) {
                    releaseStick();
                } else if (id == lookPointer) {
                    camera.up(id);
                    lookPointer = -1;
                    if (!gameMode) endMenuTouch(false, x, y);
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                releaseInputs();
                break;
            default:
                break;
        }
        scheduleIdleFade();
        invalidate();
        return true;
    }

    // ---- settings panel ----
    private void changeSetting(Setting s, int index) {
        if (s.key.equals("lsfg_dll")) {
            if (index == -2) clearLsfgDll();
            else chooseLsfgDll();
            return;
        }
        if (index < 0 || index >= s.values.length) return;
        boolean hapticPreview = s.key.equals("ui_edge_sprint_haptic_strength");
        if (index == s.index) {
            if (hapticPreview) previewSprintHaptics(s);
            return;
        }
        s.index = index;
        prefs.edit().putInt(s.key, s.index).apply();
        if (!hapticPreview) buzz();
        if (s.key.equals("fps_limit")) nativeSetFpsLimit(s.value());
        else if (s.restart) restartNeeded = true;
        if (s.engine) writeEngineSettings();
        applyUiSettings();
        if (hapticPreview) previewSprintHaptics(s);
    }

    private void previewSprintHaptics(Setting strength) {
        EdgeSprintHaptics.Result result = sprintHaptics.preview();
        String message;
        switch (result) {
            case REQUESTED: message = "已请求“" + strength.names[strength.index] + "”档震动测试"; break;
            case DENIED: message = "系统拒绝了震动请求，请检查应用和系统震动设置"; break;
            default: message = "未获取到可用的系统震动器，请保留日志以便检查"; break;
        }
        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }

    private File getLsfgDllFile() {
        File base = getContext().getExternalFilesDir(null);
        return base == null ? new File(getContext().getFilesDir(), "lossless/Lossless.dll")
                : new File(base, "lossless/Lossless.dll");
    }

    private void chooseLsfgDll() {
        if (!(getContext() instanceof Activity)) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        ((Activity) getContext()).startActivityForResult(intent, REQUEST_LSFG_DLL);
    }

    private void clearLsfgDll() {
        getLsfgDllFile().delete();
        settings[settings.length - 1].index = 0;
        prefs.edit().putInt("lsfg_dll", 0).apply();
        restartNeeded = true;
        Toast.makeText(getContext(), "已移除 Lossless.dll，重启后生效", Toast.LENGTH_SHORT).show();
        invalidate();
    }

    void onLsfgFileSelected(Uri uri) {
        if (uri == null) return;
        File target = getLsfgDllFile();
        File temp = new File(target.getParentFile(), "Lossless.dll.import");
        target.getParentFile().mkdirs();
        try (InputStream in = getContext().getContentResolver().openInputStream(uri);
                OutputStream out = new java.io.FileOutputStream(temp)) {
            if (in == null) throw new java.io.IOException("无法读取所选文件");
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0;) out.write(buffer, 0, n);
        } catch (Exception e) {
            temp.delete();
            Toast.makeText(getContext(), "读取 DLL 失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        try {
            String error = nativeCheckLsfgDll(temp.getAbsolutePath());
            if (error != null) {
                temp.delete();
                Toast.makeText(getContext(), "Lossless.dll 无法使用：" + error, Toast.LENGTH_LONG).show();
                return;
            }
            boolean tested = nativeLsfgDllTested(temp.getAbsolutePath());
            Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            settings[settings.length - 1].index = tested ? 1 : 2;
            prefs.edit().putInt("lsfg_dll", settings[settings.length - 1].index).apply();
            restartNeeded = true;
            String message = tested ? "Lossless.dll 已验证，重启后可启用帧生成"
                    : "DLL 结构可用，但着色器版本未验证；请留意画面异常或闪退";
            Toast.makeText(getContext(), message, Toast.LENGTH_LONG).show();
            invalidate();
        } catch (UnsatisfiedLinkError e) {
            temp.delete();
            Toast.makeText(getContext(), "当前 DXVK 不支持 DLL 校验，请安装新版 APK", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            temp.delete();
            Toast.makeText(getContext(), "保存 DLL 失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Rewrites the engine keys in protore.ini (next to game/), keeping every other line. */
    private void writeEngineSettings() {
        File dir = getContext().getExternalFilesDir(null);
        if (dir == null) return;
        File ini = new File(dir, "protore.ini");
        StringBuilder out = new StringBuilder();
        String dxvkConfig = "";
        try {
            if (ini.exists()) {
                for (String line : new String(Files.readAllBytes(ini.toPath()), StandardCharsets.UTF_8).split("\n")) {
                    String k = line.split("=", 2)[0].trim();
                    if (k.equals("dxvk_config")) {
                        String[] pair = line.split("=", 2);
                        if (pair.length == 2) {
                            String value = pair[1].split("[#;]", 2)[0].trim();
                            if (!value.isEmpty()) dxvkConfig = dxvkConfig.isEmpty() ? value : dxvkConfig + ", " + value;
                        }
                        continue;
                    }
                    boolean ours = false;
                    for (Setting s : settings) ours |= s.engine && s.key.equals(k);
                    if (!ours && !line.trim().isEmpty()) out.append(line).append('\n');
                }
            }
            for (Setting s : settings) {
                if (s.engine && !s.key.equals("output_gamma"))
                    out.append(s.key).append(" = ").append(s.value()).append('\n');
            }
            dxvkConfig = withOutputGamma(dxvkConfig, setting("output_gamma").value());
            if (!dxvkConfig.isEmpty()) out.append("dxvk_config = ").append(dxvkConfig).append('\n');
            try (FileWriter w = new FileWriter(ini)) {
                w.write(out.toString());
            }
        } catch (Exception ignored) {
            // settings stay in effect for the UI; the engine keeps its previous values
        }
    }

    private static String withOutputGamma(String existing, int gamma) {
        List<String> options = new ArrayList<>();
        for (String item : existing.split(",")) {
            String option = item.trim();
            int equals = option.indexOf('=');
            String key = equals < 0 ? option : option.substring(0, equals).trim();
            if (!option.isEmpty() && !key.equalsIgnoreCase("d3d9.outputgamma")) options.add(option);
        }
        if (gamma != 100) options.add("d3d9.outputGamma = " + gamma);
        return String.join(", ", options);
    }

    private static int migrateGammaPreference(SharedPreferences preferences, int defaultIndex) {
        final String versionKey = "output_gamma_range_version";
        int index = preferences.getInt("output_gamma", -1);
        if (preferences.getInt(versionKey, 0) < 1) {
            if (index >= 0 && index <= 4) {
                int[] previousValues = {80, 90, 100, 110, 120};
                index = previousValues[index] - 50;
            } else if (index < 0) {
                index = defaultIndex;
            }
            index = Math.max(0, Math.min(250, index));
            preferences.edit().putInt(versionKey, 1).putInt("output_gamma", index).apply();
        }
        return index < 0 ? defaultIndex : index;
    }

    private static String[] percentChoices(int minimum, int maximum) {
        String[] choices = new String[maximum - minimum + 1];
        for (int value = minimum; value <= maximum; value++) choices[value - minimum] = value + "%";
        return choices;
    }

    private static int[] percentValues(int minimum, int maximum) {
        int[] values = new int[maximum - minimum + 1];
        for (int value = minimum; value <= maximum; value++) values[value - minimum] = value;
        return values;
    }

    private void restartApp() {
        Context ctx = getContext();
        Intent intent = new Intent(ctx, ProtoActivity.class);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, intent,
                PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.set(AlarmManager.RTC, System.currentTimeMillis() + 400, pi);
        if (ctx instanceof Activity) ((Activity) ctx).finishAffinity();
        System.exit(0);
    }

    // ---- drawing ----
    private int alpha(int color, float a) {
        return Color.argb(Math.round(Color.alpha(color) * a * opacity), Color.red(color), Color.green(color),
                Color.blue(color));
    }

    private void hexagon(float cx, float cy, float r) {
        path.reset();
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i + Math.PI / 6;
            float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
    }

    /** Prototype's bracket corners around a rectangle. */
    private void brackets(Canvas c, RectF r, float len, Paint p) {
        c.drawLine(r.left, r.top, r.left + len, r.top, p);
        c.drawLine(r.left, r.top, r.left, r.top + len, p);
        c.drawLine(r.right, r.top, r.right - len, r.top, p);
        c.drawLine(r.right, r.top, r.right, r.top + len, p);
        c.drawLine(r.left, r.bottom, r.left + len, r.bottom, p);
        c.drawLine(r.left, r.bottom, r.left, r.bottom - len, p);
        c.drawLine(r.right, r.bottom, r.right - len, r.bottom, p);
        c.drawLine(r.right, r.bottom, r.right, r.bottom - len, p);
    }

    private void drawButton(Canvas c, Button b) {
        final boolean down = b.pointer >= 0 || b.isSprintToggle() && autoRun;
        final boolean held = b.pointer >= 0;
        b.pressAnimation.update(down, held, SystemClock.uptimeMillis());
        final float visualScale = b.pressAnimation.scale();
        final float amount = b.pressAnimation.highlight();
        if (b.pointer >= 0 && b.wheel) {  // Only selection wheels draw the original line and finger ring.
            edge.setStrokeWidth(3 * density);
            edge.setColor(0xccffffff);
            c.drawLine(b.cx, b.cy, b.fx, b.fy, edge);
            c.drawCircle(b.fx, b.fy, 10 * density, edge);
        }
        float savedOpacity = opacity;
        opacity *= editing ? Math.max(0.3f, b.hidden ? 0.3f : b.opacityFactor) : b.opacityFactor;
        if (isPromptButton(b)) opacity = Math.max(0.65f, opacity);
        float extent = Math.max(b.r * ButtonPressAnimation.PRESSED_SCALE * 1.24f, b.r + 12 * density);
        if (b.pressAnimation.isAnimating()) {
            // Only the short transition needs live paths. Stable states keep their two-state bitmap cache.
            int layer = c.saveLayerAlpha(b.cx - extent, b.cy - extent, b.cx + extent, b.cy + extent,
                    Math.round(255 * opacity));
            paintButton(c, b, b.cx, b.cy, amount, visualScale);
            c.restoreToCount(layer);
            postInvalidateOnAnimation();
        } else {
            Bitmap bmp = cached("hud-three-arc:" + b.label + ":" + down + ":" + held + ":" + b.r
                            + (b.isSprintToggle() ? ":" + autoRun : ""), extent,
                    (cc, x, y) -> paintButton(cc, b, x, y, amount, visualScale));
            blitCentered(c, bmp, b.cx, b.cy);
        }
        opacity = savedOpacity;
        if (editing && b.hidden) {
            text.setTextSize(10 * density);
            text.setColor(0xffbbbbbb);
            c.drawText("已隐藏", b.cx, b.cy + b.r + 10 * density, text);
        }
    }

    private void paintButton(Canvas c, Button b, float bx, float by, float amount, float visualScale) {
        buttonPainter.draw(c, bx, by, b.r * visualScale, density * visualScale, b.label, amount,
                b.isSprintToggle() ? (autoRun ? "开启" : "关闭") : null);
    }

    private void drawStick(Canvas c) {
        float savedOpacity = opacity;
        opacity *= editing ? Math.max(0.3f, stickHidden ? 0.3f : stickOpacity) : stickOpacity;
        blitCentered(c, cached("stick:" + stickR, stickR + 12 * density, this::paintStickBase), stickX, stickY);
        if (autoRun) {
            edge.setColor(alpha(stickRun ? 0xffffd469 : 0xaaa98442, 1f));
            edge.setStrokeWidth((stickRun ? 1.8f : 1f) * density);
            c.drawCircle(stickX, stickY, stickR * sprintThreshold, edge);
        }
        final boolean held = stickPointer >= 0;
        blitCentered(c, cached("knob:" + held + stickR, stickR * 0.5f + 4 * density,
                (cc, x, y) -> paintKnob(cc, x, y, held)), knobX, knobY);
        opacity = savedOpacity;
        if (editing && stickHidden) {
            text.setTextSize(10 * density);
            text.setColor(0xffbbbbbb);
            c.drawText("外观已隐藏 · 仍可操作", stickHomeX, stickHomeY + stickR + 12 * density, text);
        }
    }

    private void paintKnob(Canvas c, float x, float y, boolean held) {
        hexagon(x, y, stickR * 0.42f);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(alpha(held ? 0xe0c01a10 : 0xa0300806, 1f));
        c.drawPath(path, fill);
        edge.setStrokeWidth(1.6f * density);
        edge.setColor(alpha(0xffff6a5e, 1f));
        c.drawPath(path, edge);
    }

    private void paintStickBase(Canvas c, float stickX, float stickY) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(alpha(0x700b0b0b, 1f));
        c.drawCircle(stickX, stickY, stickR, fill);
        glow.setStrokeWidth(4 * density);
        glow.setColor(alpha(RED, 0.5f));
        c.drawCircle(stickX, stickY, stickR, glow);
        edge.setStrokeWidth(1.6f * density);
        edge.setColor(alpha(RED, 0.9f));
        c.drawCircle(stickX, stickY, stickR, edge);
        // tick marks every 30 degrees, longer on the four directions
        for (int i = 0; i < 12; i++) {
            double a = Math.PI / 6 * i;
            float in = stickR * (i % 3 == 0 ? 0.80f : 0.88f);
            c.drawLine(stickX + (float) Math.cos(a) * in, stickY + (float) Math.sin(a) * in,
                    stickX + (float) Math.cos(a) * stickR, stickY + (float) Math.sin(a) * stickR, edge);
        }
    }

    private void drawPill(Canvas c, RectF r, String label, boolean active) {
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(alpha(active ? 0xc08a120c : 0xa00b0b0b, 1f));
        c.drawRect(r, fill);
        edge.setStrokeWidth(1.5f * density);
        edge.setColor(alpha(RED, 1f));
        brackets(c, r, 9 * density, edge);
        text.setTextSize(14 * density);
        float measured = text.measureText(label);
        text.setTextSize(Math.min(Math.min(14 * density, r.height() * 0.43f),
                measured > 0 ? 14 * density * Math.max(1, r.width() - 12 * density) / measured : 14 * density));
        text.setColor(alpha(0xffffe0dc, 1f));
        c.drawText(label, r.centerX(), r.centerY() + text.getTextSize() * 0.35f, text);
    }

    private void drawGear(Canvas c) {
        final float unit = density * settingsControl.size;
        Bitmap icon = cached("settings-gear:" + unit, 16 * unit, (canvas, cx, cy) -> {
            float radius = 13 * unit;
            Path shape = new Path();
            float[] angles = {-.5f, -.30f, -.22f, .22f, .30f, .5f};
            for (int tooth = 0; tooth < 8; tooth++) {
                for (int point = 0; point < angles.length; point++) {
                    double a = (tooth + angles[point]) * Math.PI / 4;
                    float r = radius * (point == 2 || point == 3 ? 1f : .74f);
                    float x = cx + (float)Math.cos(a) * r, y = cy + (float)Math.sin(a) * r;
                    if (tooth == 0 && point == 0) shape.moveTo(x, y); else shape.lineTo(x, y);
                }
            }
            shape.close();
            shape.addCircle(cx, cy, radius * .31f, Path.Direction.CCW);
            shape.setFillType(Path.FillType.EVEN_ODD);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(alpha(RED, 1f));
            canvas.drawPath(shape, fill);
        });
        blitCentered(c, icon, gearRect.centerX(), gearRect.centerY());
    }

    private void drawPerf(Canvas c) {
        float fps, presentedFps, ms, refreshRate;
        int mem;
        try {
            fps = nativeFps();
            presentedFps = nativePresentedFps();
            ms = nativeFrameMs();
            mem = nativeMemoryMiB();
        } catch (UnsatisfiedLinkError e) {
            return;
        }
        Display display = getDisplay();
        refreshRate = display == null ? 0f : display.getRefreshRate();
        String line = String.format("游戏 %.0f / 输出 %.0f FPS · 屏幕 %.0f Hz · %.1f ms · %d MB",
                fps, presentedFps, refreshRate, ms, mem);
        text.setTextSize(13 * density);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(presentedFps >= 100 ? 0xff7dff7a : presentedFps >= 50 ? 0xffffd060 : 0xffff5a4a);
        c.drawText(line, 16 * density, 74 * density, text);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPanel(Canvas c) {
        android.util.DisplayMetrics metrics = getContext().getResources().getDisplayMetrics();
        float fontScale = metrics.scaledDensity > 0 ? metrics.scaledDensity / density : 1;
        settingsPanel.draw(c, getWidth(), getHeight(), fontScale, settingsSafeInsets());
    }

    private float[] settingsSafeInsets() {
        float[] safe = new float[4];
        android.view.WindowInsets insets = getRootWindowInsets();
        if (insets == null) return safe;
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            safe[0] = i.left; safe[1] = i.top; safe[2] = i.right; safe[3] = i.bottom;
        } else {
            safe[0] = insets.getSystemWindowInsetLeft(); safe[1] = insets.getSystemWindowInsetTop();
            safe[2] = insets.getSystemWindowInsetRight(); safe[3] = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.view.DisplayCutout cutout = insets.getDisplayCutout();
                safe[0] = Math.max(safe[0], cutout.getSafeInsetLeft());
                safe[1] = Math.max(safe[1], cutout.getSafeInsetTop());
                safe[2] = Math.max(safe[2], cutout.getSafeInsetRight());
                safe[3] = Math.max(safe[3], cutout.getSafeInsetBottom());
            }
        }
        return safe;
    }

    private void editorPill(Canvas c, RectF rect, String label, float x, float y, float w, float h, boolean active) {
        rect.set(x, y, x + w, y + h);
        drawPill(c, rect, label, active);
    }

    private void clearDisplayModeRects() {
        for (RectF rect : displayModeRects) rect.setEmpty();
    }

    private void drawCompactEditorPanel(Canvas c) {
        renameButtonRect.setEmpty();
        float u = density;
        float gap = 4 * u, pad = 6 * u, cellH = 34 * u;
        float width = Math.min(getWidth() - 20 * u, 420 * u);
        if (width <= 0) return;
        float[] safe = settingsSafeInsets();
        float left = 10 * u, top = Math.max(8 * u, safe[1]);
        float topRowBottom = top + pad + cellH + pad;
        float rightLimit = getWidth() - 10 * u;
        if (editorCollapsed) {
            for (Button b : buttons) {
                if (visible(b) && b.cy - b.r < topRowBottom && b.cx - b.r > left) {
                    rightLimit = Math.min(rightLimit, b.cx - b.r - gap);
                }
            }
            width = Math.min(width, rightLimit - left);
        }
        boolean verticalToolbar = editorCollapsed && width < 140 * u;
        if (verticalToolbar) width = Math.min(getWidth() - 20 * u, 52 * u);
        if (width <= 0) return;
        int rows = editorCollapsed ? 1 : (selected != null || selectedStick ? 4 : 3);
        float height = verticalToolbar ? pad * 2 + 3 * cellH + 2 * gap
                : pad * 2 + rows * cellH + Math.max(0, rows - 1) * gap;
        editorBounds.set(left, top, left + width, top + height);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xee0b0b0b);
        c.drawRoundRect(editorBounds, 5 * u, 5 * u, fill);

        float x = left + pad, y = top + pad, inner = width - 2 * pad;
        if (verticalToolbar) {
            float buttonW = inner;
            editorPill(c, doneRect, "完成", x, y, buttonW, cellH, true);
            editorPill(c, cancelEditRect, "取消", x, y + cellH + gap, buttonW, cellH, false);
            editorPill(c, collapseRect, "更多", x, y + 2 * (cellH + gap), buttonW, cellH, false);
            resetRect.setEmpty(); smallerRect.setEmpty(); biggerRect.setEmpty(); clearDisplayModeRects();
            return;
        }
        float third = (inner - 2 * gap) / 3;
        editorPill(c, doneRect, "完成", x, y, third, cellH, true);
        editorPill(c, cancelEditRect, "取消", x + third + gap, y, third, cellH, false);
        editorPill(c, collapseRect, editorCollapsed ? "更多" : "收起",
                x + 2 * (third + gap), y, third, cellH, false);
        if (editorCollapsed) {
            resetRect.setEmpty(); smallerRect.setEmpty(); biggerRect.setEmpty(); clearDisplayModeRects();
            return;
        }

        y += cellH + gap;
        float cell = (inner - 4 * gap) / 5;
        editorPill(c, resetRect, "恢复默认", x, y, cell, cellH, false);
        String selection = selected != null ? selected.label : selectedStick ? "摇杆" : "按键";
        editorPill(c, selectRect, "选择：" + selection, x + cell + gap, y, cell, cellH, false);
        boolean saved = prefs.getBoolean(slotPrefix(layoutSlot) + "saved", false);
        editorPill(c, slotRect, "布局 " + (layoutSlot + 1) + (saved ? "已存" : "空"),
                x + 2 * (cell + gap), y, cell, cellH, false);
        editorPill(c, saveSlotRect, "保存", x + 3 * (cell + gap), y, cell, cellH, false);
        editorPill(c, loadSlotRect, "读取", x + 4 * (cell + gap), y, cell, cellH, false);

        y += cellH + gap;
        float presetCell = (inner - 4 * gap) / 5;
        editorPill(c, presetRect, PRESET_NAMES[layoutPreset], x, y, presetCell, cellH, false);
        editorPill(c, applyPresetRect, "应用预设", x + presetCell + gap, y, presetCell, cellH, false);
        if (selected != null || selectedStick) {
            editorPill(c, smallerRect, "−", x + 2 * (presetCell + gap), y, presetCell, cellH, false);
            float size = selected != null ? selected.size : stickSize;
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(12 * u);
            text.setColor(0xffffe0dc);
            if (selected != null && selected.custom) {
                editorPill(c, renameButtonRect, Math.round(size * 100) + "% · 改名",
                        x + 3 * (presetCell + gap), y, presetCell, cellH, false);
            } else {
                c.drawText("大小 " + Math.round(size * 100) + "%",
                        x + 3 * (presetCell + gap) + presetCell / 2, y + cellH * .66f, text);
            }
            editorPill(c, biggerRect, "+", x + 4 * (presetCell + gap), y, presetCell, cellH, false);
            y += cellH + gap;
            if (selected == settingsControl) {
                opacityRect.setEmpty(); visibilityRect.setEmpty(); hitSizeRect.setEmpty();
                clearDisplayModeRects(); deleteButtonRect.setEmpty();
                editorPill(c, manageButtonsRect, "按键管理", x, y, inner, cellH, false);
                return;
            }
            boolean custom = selected != null && selected.custom;
            float scopeWidth = custom ? Math.min(126 * u, inner * 0.34f) : 0;
            float propertyCell = custom ? (inner - scopeWidth - 5 * gap) / 5
                    : (inner - 4 * gap) / 5;
            float opacity = selected != null ? selected.opacityFactor : stickOpacity;
            boolean hidden = selected != null ? selected.hidden : stickHidden;
            editorPill(c, opacityRect, "透" + Math.round(opacity * 100) + "%",
                    x, y, propertyCell, cellH, false);
            String visibility = hidden ? "显示" : "隐藏";
            editorPill(c, visibilityRect, visibility, x + propertyCell + gap, y, propertyCell, cellH, !hidden);
            float hit = selected != null ? selected.hitScale : stickHitScale;
            editorPill(c, hitSizeRect, "区" + Math.round(hit * 100) + "%",
                    x + 2 * (propertyCell + gap), y, propertyCell, cellH, false);
            if (custom) {
                float scopeGap = 2 * u, scopeCell = (scopeWidth - 2 * scopeGap) / 3;
                float scopeX = x + 3 * (propertyCell + gap);
                String[] labels = {"游戏", "菜单", "始终"};
                for (int mode = DISPLAY_GAME; mode <= DISPLAY_ALWAYS; mode++) {
                    editorPill(c, displayModeRects[mode], labels[mode],
                            scopeX + mode * (scopeCell + scopeGap), y, scopeCell, cellH,
                            selected.displayMode == mode);
                }
                float manageX = scopeX + scopeWidth + gap;
                editorPill(c, manageButtonsRect, "管理", manageX, y, propertyCell, cellH, false);
                editorPill(c, deleteButtonRect, "删", manageX + propertyCell + gap, y,
                        propertyCell, cellH, false);
            } else {
                clearDisplayModeRects();
                editorPill(c, manageButtonsRect, "管理", x + 3 * (propertyCell + gap),
                        y, propertyCell, cellH, false);
                if (selected != null) editorPill(c, deleteButtonRect, "删",
                        x + 4 * (propertyCell + gap), y, propertyCell, cellH, false);
                else deleteButtonRect.setEmpty();
            }
        } else {
            smallerRect.setEmpty(); biggerRect.setEmpty(); opacityRect.setEmpty();
            visibilityRect.setEmpty(); hitSizeRect.setEmpty(); clearDisplayModeRects();
            managerPill(c, manageButtonsRect, "按键管理", x + 2 * (presetCell + gap), y,
                    presetCell, cellH, false);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(10 * u);
            text.setColor(0xffc8b7b4);
            c.drawText(editorMessage, x + 3 * (presetCell + gap) + presetCell * 1.5f,
                    y + cellH * .66f, text);
            deleteButtonRect.setEmpty();
        }
    }

    private void drawEditor(Canvas c) {
        renameButtonRect.setEmpty();
        c.drawColor(0x66000000);
        text.setTextAlign(Paint.Align.CENTER);
        drawStick(c);
        for (Button b : buttons) {
            if (visible(b)) drawButton(c, b);
        }
        drawGear(c);
        if (selected != null || selectedStick) {
            float sx = selected != null ? selected.cx : stickHomeX, sy = selected != null ? selected.cy : stickHomeY;
            float sr = selected != null ? selected.r : stickR;
            edge.setStrokeWidth(2.5f * density);
            edge.setColor(0xffffffff);
            c.drawCircle(sx, sy, sr + 6 * density, edge);
            edge.setStrokeWidth(1 * density);
            edge.setColor(0xffffc04d);
            c.drawCircle(sx, sy, sr * (selected != null ? selected.hitScale : stickHitScale) * (float)Math.sqrt(1.25), edge);
        }
        if (buttonManagerOpen) {
            drawButtonManager(c);
            return;
        }
        if (compactEditor()) {
            drawCompactEditorPanel(c);
            return;
        }
        clearDisplayModeRects();
        float u = Math.min(density, Math.max(0.1f, (getHeight() - 28 * density) / 336));
        float left = 14 * density, top = 14 * density;
        float width = Math.min(360 * density, getWidth() * 0.45f), gap = 8 * u;
        float panelHeight = editorCollapsed ? 50 : (selected != null || selectedStick ? 378 : 336);
        float maxAboveStick = (stickHomeY - stickR - top - 4 * u) / u;
        editorBounds.set(left, top, left + width, top + Math.min(panelHeight, maxAboveStick) * u);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xee0b0b0b);
        c.drawRect(editorBounds, fill);
        float x = left + gap, y = top + gap, inner = width - 2 * gap, cell = (inner - 2 * gap) / 3;
        editorPill(c, doneRect, "完成", x, y, cell, 34 * u, true);
        editorPill(c, cancelEditRect, "取消", x + cell + gap, y, cell, 34 * u, false);
        editorPill(c, collapseRect, editorCollapsed ? "展开" : "收起", x + 2 * (cell + gap), y, cell, 34 * u, false);
        if (editorCollapsed) return;
        y += 42 * u;
        editorPill(c, resetRect, "恢复默认", x, y, cell, 34 * u, false);
        String selection = selected != null ? selected.label : selectedStick ? "摇杆" : "按键";
        editorPill(c, selectRect, "选择：" + selection + " ›", x + cell + gap, y, inner - cell - gap, 34 * u, false);
        y += 42 * u;
        boolean saved = prefs.getBoolean(slotPrefix(layoutSlot) + "saved", false);
        editorPill(c, slotRect, "布局 " + (layoutSlot + 1) + (saved ? " · 已存" : " · 空"), x, y, cell, 34 * u, false);
        editorPill(c, saveSlotRect, "保存到槽", x + cell + gap, y, cell, 34 * u, false);
        editorPill(c, loadSlotRect, "读取", x + 2 * (cell + gap), y, cell, 34 * u, false);
        y += 42 * u;
        float half = (inner - gap) / 2;
        editorPill(c, presetRect, PRESET_NAMES[layoutPreset] + " ›", x, y, half, 34 * u, false);
        editorPill(c, applyPresetRect, "应用预设", x + half + gap, y, half, 34 * u, false);
        y += 51 * u;
        text.setTextSize(11 * u);
        text.setColor(0xffc8b7b4);
        float messageWidth = text.measureText(editorMessage);
        if (messageWidth > inner) text.setTextSize(11 * u * inner / messageWidth);
        c.drawText(editorMessage, left + width / 2, y, text);
        y += 13 * u;
        if (selected != null || selectedStick) {
            float size = selected != null ? selected.size : stickSize;
            editorPill(c, smallerRect, "−", x, y, 38 * u, 34 * u, false);
            editorPill(c, biggerRect, "+", x + inner - 38 * u, y, 38 * u, 34 * u, false);
            text.setTextSize(13 * u);
            text.setColor(0xffffe0dc);
            c.drawText(selection + " · 大小 " + Math.round(size * 100) + "%", left + width / 2, y + 23 * u, text);
            y += 42 * u;
            float propertyCell = (inner - gap) / 2;
            if (selected == settingsControl) {
                opacityRect.setEmpty(); visibilityRect.setEmpty(); hitSizeRect.setEmpty();
                clearDisplayModeRects(); deleteButtonRect.setEmpty();
                editorPill(c, manageButtonsRect, "按键管理", x, y, inner, 34 * u, false);
                return;
            }
            float value = selected != null ? selected.opacityFactor : stickOpacity;
            boolean hidden = selected != null ? selected.hidden : stickHidden;
            editorPill(c, opacityRect, "透明 " + Math.round(value * 100) + "%", x, y, propertyCell, 34 * u, false);
            String visibilityLabel = selectedStick
                    ? (hidden ? "仅隐藏外观 · 点按显示" : "已显示 · 仅隐藏外观")
                    : (hidden ? "已隐藏 · 点按显示" : "已显示 · 点按隐藏");
            editorPill(c, visibilityRect, visibilityLabel, x + propertyCell + gap, y,
                    propertyCell, 34 * u, !hidden);
            y += 42 * u;
            float hit = selected != null ? selected.hitScale : stickHitScale;
            if (selected != null && selected.custom) {
                float hitWidth = inner * 0.4f;
                editorPill(c, hitSizeRect, "触控范围 " + Math.round(hit * 100) + "%",
                        x, y, hitWidth, 34 * u, false);
                float scopeX = x + hitWidth + gap, scopeGap = 4 * u;
                float scopeCell = (inner - hitWidth - gap - 2 * scopeGap) / 3;
                String[] labels = {"游戏", "菜单", "始终"};
                for (int mode = DISPLAY_GAME; mode <= DISPLAY_ALWAYS; mode++) {
                    editorPill(c, displayModeRects[mode], labels[mode],
                            scopeX + mode * (scopeCell + scopeGap), y, scopeCell, 34 * u,
                            selected.displayMode == mode);
                }
            } else {
                editorPill(c, hitSizeRect, "触控范围 " + Math.round(hit * 100) + "%（金色圈）",
                        x, y, inner, 34 * u, false);
            }
            y += 42 * u;
            if (selected != null && selected.custom) {
                float third = (inner - 2 * gap) / 3;
                editorPill(c, renameButtonRect, "重命名", x, y, third, 34 * u, false);
                editorPill(c, manageButtonsRect, "按键管理", x + third + gap, y, third, 34 * u, false);
                editorPill(c, deleteButtonRect, "删除", x + 2 * (third + gap), y, third, 34 * u, false);
            } else {
                editorPill(c, manageButtonsRect, "按键管理", x, y, propertyCell, 34 * u, false);
                if (selected != null) editorPill(c, deleteButtonRect, "删除当前按键",
                    x + propertyCell + gap, y, propertyCell, 34 * u, false);
                else deleteButtonRect.setEmpty();
            }
        } else {
            smallerRect.setEmpty();
            biggerRect.setEmpty();
            opacityRect.setEmpty();
            visibilityRect.setEmpty();
            hitSizeRect.setEmpty();
            deleteButtonRect.setEmpty();
            text.setTextSize(10 * u);
            text.setColor(0xffc8b7b4);
            c.drawText(editorMessage, left + width / 2, y + 26 * u, text);
            managerPill(c, manageButtonsRect, "按键管理", x, y + 42 * u, inner, 34 * u, false);
        }
    }

    // Screenshot of this layer for testing (the game's own shot_now trigger only has the game frame): a file named
    // ui_shot_now in the app's files folder makes the controls draw themselves into ui_shot.png there.
    private final Runnable uiShotPoll = new Runnable() {
        @Override public void run() {
            File dir = getContext().getExternalFilesDir(null);
            File trigger = dir == null ? null : new File(dir, "ui_shot_now");
            if (trigger != null && trigger.delete() && getWidth() > 0) {
                Bitmap bmp = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
                draw(new Canvas(bmp));
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(new File(dir, "ui_shot.png"))) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
                } catch (java.io.IOException ignored) {
                    // a test aid only
                }
                bmp.recycle();
            }
            postDelayed(this, 1000);
        }
    };

    private final Runnable modePoll = new Runnable() {
        @Override public void run() {
            if (!modePolling) return;
            // Sample independently even if the existing automatic mode reader is unavailable.
            updateActionPrompt(windowFocused ? EngineGrabPrompt.read() : EngineGrabPrompt.HIDDEN);
            if (windowFocused && !modeReaderUnavailable) {
                try {
                    if (!modeReaderChecked) {
                        modeReaderChecked = true;
                        modeReaderUnavailable = !EngineUiMode.isAvailable();
                        if (modeReaderUnavailable) Log.w("protore", "Automatic touch mode engine binding unavailable");
                    }
                    if (!modeReaderUnavailable) updateEngineMode(EngineUiMode.readMode(), SystemClock.uptimeMillis());
                }
                catch (UnsatisfiedLinkError missing) {
                    modeReaderUnavailable = true;
                    Log.w("protore", "Automatic touch mode reader unavailable; manual mode retained");
                }
            }
            if (modePolling) postDelayed(this, 50);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        viewAttached = true;
        scheduleIdleFade();
        postDelayed(uiShotPoll, 1000);
        modePolling = true;
        modeReaderUnavailable = false;
        modeReaderChecked = false;
        updateActionPrompt(EngineGrabPrompt.HIDDEN);
        postDelayed(modePoll, 50);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (renameDialog != null) { renameDialog.dismiss(); renameDialog = null; }
        settingsPanel.cancelGesture();
        viewAttached = false;
        removeCallbacks(idleFadeTick);
        idleFade.clearFingers();
        modePolling = false;
        updateActionPrompt(EngineGrabPrompt.HIDDEN);
        removeCallbacks(modePoll);
        releaseInputs();
        removeCallbacks(uiShotPoll);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (editing) {
            drawEditor(canvas);
            return;
        }
        if (panelOpen) {
            drawPanel(canvas);
            return;
        }
        float fade = controlFadeAlpha(SystemClock.uptimeMillis());
        if (fade > 0) {
            int layer = fade < 1 ? canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * fade)) : -1;
            if (!hideModeButton && !controlsHidden()) drawPill(canvas, modeRect, gameMode ? "游戏" : "菜单", gameMode);
            drawGear(canvas);
            if (gameMode && !controlsHidden() && !stickHidden) drawStick(canvas);
            for (Button b : buttons) {
                if (visible(b) && !isPromptButton(b)) drawButton(canvas, b);
            }
            if (layer >= 0) canvas.restoreToCount(layer);
        }
        // Required tutorial input stays readable when idle fading has hidden the rest of the overlay.
        Button prompt = promptButton();
        if (isPromptButton(prompt)) drawButton(canvas, prompt);
        if (showFps) drawPerf(canvas);
    }
}
