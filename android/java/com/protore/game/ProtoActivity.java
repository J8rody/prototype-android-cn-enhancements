package com.protore.game;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.system.ErrnoException;
import android.system.Os;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLSurface;

/** SDL's activity running the native port (libmain.so: the recompiled engine and its platform layer). */
public class ProtoActivity extends SDLActivity {
    private static volatile boolean runningGame;
    static boolean hasRunningGame(){return runningGame;}
    private TouchControls touchControls;
    private boolean systemBackKeyDown;
    private Runnable unregisterSystemBack;

    /** One committed Android Back action follows the same Esc path as the on-screen menu button. */
    protected void onSystemBackRequested() {
        if (touchControls != null && !mBrokenLibraries && mSDLThread != null && !isFinishing())
            touchControls.onSystemBack();
    }

    @Override
    public void onBackPressed() {
        onSystemBackRequested();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && (event.getSource() & InputDevice.SOURCE_MOUSE) != InputDevice.SOURCE_MOUSE) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                systemBackKeyDown = true;
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                boolean committed = systemBackKeyDown && !event.isCanceled();
                systemBackKeyDown = false;
                if (committed) onSystemBackRequested();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void registerSystemBackCallback() {
        if (Build.VERSION.SDK_INT >= 33 && unregisterSystemBack == null)
            unregisterSystemBack = SystemBackApi33.register(this, this::onSystemBackRequested);
    }

    private void unregisterSystemBackCallback() {
        Runnable unregister = unregisterSystemBack;
        unregisterSystemBack = null;
        if (unregister != null) unregister.run();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) systemBackKeyDown = false;
        super.onWindowFocusChanged(hasFocus);
    }

    // Keep API 33 classes out of the Activity's field/method signatures on Android 8 through 12.
    @android.annotation.TargetApi(33)
    private static final class SystemBackApi33 {
        static Runnable register(ProtoActivity activity, Runnable committed) {
            android.window.OnBackInvokedDispatcher dispatcher = activity.getOnBackInvokedDispatcher();
            android.window.OnBackInvokedCallback callback = committed::run;
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            return () -> dispatcher.unregisterOnBackInvokedCallback(callback);
        }
    }

    @Override
    protected String[] getLibraries() {
        boolean modern = modernCpu();
        String main = modern ? "main" : "main_v80";
        String patch = modern ? "bink_patch" : "bink_patch_v80";
        File modeFile = new File(getApplicationInfo().nativeLibraryDir, "libtouch_mode.so");
        // SDL resolves SDL_main in the LAST library; the observer must precede main/Bink.
        String[] libraries = modeFile.isFile()
                ? new String[] {"SDL2", "FAudio", "dxvk_d3d9", "touch_mode", main}
                : new String[] {"SDL2", "FAudio", "dxvk_d3d9", main};
        File patchFile = new File(getApplicationInfo().nativeLibraryDir, "lib" + patch + ".so");
        if (patchFile.isFile()) {
            String[] withPatch = Arrays.copyOf(libraries, libraries.length + 1);
            withPatch[libraries.length] = patch;
            libraries = withPatch;
        }
        return libraries;
    }

    /**
     * libmain.so is built for ARMv8.2 with RCpc (LDAPR keeps the emulated x86 memory ordering cheap) and LSE atomics;
     * older cores (Cortex-A53/A73, e.g. Snapdragon 6xx) get libmain_v80.so, built for ARMv8.0. Every core must have
     * both features: big.LITTLE phones list each core's features separately.
     */
    private static boolean modernCpu() {
        int cores = 0;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            for (String line; (line = r.readLine()) != null;) {
                if (!line.startsWith("Features")) continue;
                List<String> features = Arrays.asList(line.substring(line.indexOf(':') + 1).trim().split("\\s+"));
                if (!features.contains("atomics") || !features.contains("lrcpc")) return false;
                ++cores;
            }
        } catch (IOException e) {
            return false;
        }
        return cores > 0;
    }

    @Override
    protected SDLSurface createSDLSurface(Context context) {
        return new ProtoSurface(context);
    }

    private void configureAudio() {
        SharedPreferences prefs = getSharedPreferences("controls", MODE_PRIVATE);
        int mode = prefs.getInt(AudioBufferConfig.KEY, AudioBufferConfig.DEFAULT_INDEX);
        setEnvironment(AudioBufferConfig.ENV, Integer.toString(AudioBufferConfig.targetQuanta(mode)));
    }

    private void configureStartupLogos() {
        SharedPreferences prefs = getSharedPreferences("controls", MODE_PRIVATE);
        setEnvironment(StartupLogoConfig.ENV, StartupLogoConfig.environmentValue(
                prefs.getInt(StartupLogoConfig.KEY, StartupLogoConfig.DEFAULT_INDEX)));
    }

    private void configureGraphicsRecovery(){
        File base=getExternalFilesDir(null);if(base==null)base=getFilesDir();
        GraphicsStartupRecovery.Decision decision=GraphicsStartupRecovery.prepare(base,
                new File(getApplicationInfo().nativeLibraryDir),new GraphicsStartupRecovery.Environment(){
            public String get(String name){return Os.getenv(name);}
            public void set(String name,String value)throws ErrnoException{Os.setenv(name,value,true);}
        });
        android.util.Log.i("ProtoRE","graphics-startup: retryTurnip="+decision.retry+" "+decision.reason);
    }

    /**
     * v0.36's experimental runtime code-page hook could crash after Turnip was selected, leaving a stale fallback
     * marker. v0.38 replaces that hook with a small offline binary patch, so retry Turnip once after this update.
     * A new failure written by the native crash handler remains in place on subsequent launches.
     */
    private void resetStaleTurnipFailureOnce() {
        SharedPreferences prefs = getSharedPreferences("controls", MODE_PRIVATE);
        final String key = "debug_menu_v038_turnip_retry_done";
        if (prefs.getBoolean(key, false)) return;
        File base = getExternalFilesDir(null);
        if (base == null) base = getFilesDir();
        File failure = new File(base, "turnip_failed");
        if (!failure.exists() || failure.delete()) {
            prefs.edit().putBoolean(key, true).apply();
            android.util.Log.i("ProtoRE", "Cleared stale Turnip failure marker once after the v0.38 offline menu fix");
        } else {
            android.util.Log.w("ProtoRE", "Could not clear the stale Turnip failure marker; automatic driver fallback remains active");
        }
    }

    private void configureVulkanTestMode() {
        final String mode;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("vulkan-test-mode.txt"), StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            mode = line == null ? "" : line.trim().toLowerCase(Locale.ROOT);
        } catch (IOException absent) {
            return;
        }

        if (!"wrapper".equals(mode) && !"panvk".equals(mode)) {
            android.util.Log.e("ProtoRE", "Ignoring unknown Vulkan test mode");
            useSystemVulkanForTestFailure();
            return;
        }
        if ("panvk".equals(mode) && Build.VERSION.SDK_INT < 35) {
            android.util.Log.e("ProtoRE", "PanVK test requires Android API 35 or newer");
            useSystemVulkanForTestFailure();
            return;
        }

        File nativeDir = new File(getApplicationInfo().nativeLibraryDir);
        File bridge = new File(nativeDir, "libvulkan_icd_bridge.so");
        String icdName = "panvk".equals(mode) ? "libvulkan_panfrost.so" : "libvulkan_wrapper.so";
        File icd = new File(nativeDir, icdName);
        if (!bridge.isFile() || !icd.isFile()) {
            android.util.Log.e("ProtoRE", "Vulkan test package is incomplete; using the system driver");
            useSystemVulkanForTestFailure();
            return;
        }
        if (!prepareVulkanTestFailureState(mode)) {
            useSystemVulkanForTestFailure();
            return;
        }

        setEnvironment("PROTORE_VULKAN_DRIVER", "custom");
        setEnvironment("PROTORE_CUSTOM_DRIVER", bridge.getAbsolutePath());
        setEnvironment("PROTORE_VULKAN_ICD_PATH", icd.getAbsolutePath());
        setEnvironment("PROTORE_VULKAN_TEST_MODE", mode);
        if ("wrapper".equals(mode)) {
            setEnvironment("WRAPPER_EMULATE_BGRA8", "1");
            setEnvironment("WRAPPER_EMULATE_VULKAN_1_3", "1");
            setEnvironment("WRAPPER_VK_VERSION", "1.3");
            setEnvironment("WRAPPER_ENGINE_NAME", "DXVK");
            setEnvironment("WRAPPER_ENGINE_VK_VERSION", "1.3");
        } else {
            setEnvironment("PANVK_BC_MIP_PRIORITY", "1");
        }
        android.util.Log.i("ProtoRE", "Vulkan test mode requested: " + mode);
    }

    private boolean prepareVulkanTestFailureState(String mode) {
        File workingDir = getExternalFilesDir(null);
        if (workingDir == null) workingDir = getFilesDir();
        File state = new File(workingDir, "vulkan-test-mode-state");
        String previous = null;
        try (BufferedReader reader = new BufferedReader(new FileReader(state))) {
            previous = reader.readLine();
        } catch (IOException absent) {
            // A new test mode gets one clean attempt before crash fallback is enabled.
        }
        if (mode.equals(previous)) return true;

        File failure = new File(workingDir, "turnip_failed");
        if (failure.exists() && !failure.delete()) {
            android.util.Log.e("ProtoRE", "Could not reset the previous Vulkan test failure marker");
            return false;
        }
        try (FileOutputStream output = new FileOutputStream(state, false)) {
            output.write(mode.getBytes(StandardCharsets.US_ASCII));
        } catch (IOException error) {
            android.util.Log.e("ProtoRE", "Could not store the Vulkan test mode", error);
            return false;
        }
        return true;
    }

    private void useSystemVulkanForTestFailure() {
        setEnvironment("PROTORE_VULKAN_DRIVER", "system");
        unsetEnvironment("PROTORE_CUSTOM_DRIVER");
        unsetEnvironment("PROTORE_VULKAN_ICD_PATH");
        unsetEnvironment("PROTORE_VULKAN_TEST_MODE");
    }

    private void configureLsfg() {
        SharedPreferences prefs = getSharedPreferences("controls", MODE_PRIVATE);
        int multiplierIndex = prefs.getInt("lsfg_multiplier", 0);
        File base = getExternalFilesDir(null);
        File dll = base == null ? null : new File(base, "lossless/Lossless.dll");
        if (multiplierIndex <= 0 || multiplierIndex >= 4 || dll == null || !dll.isFile()) {
            unsetEnvironment("PROTORE_LSFG_DLL");
            unsetEnvironment("PROTORE_LSFG_MULTIPLIER");
            return;
        }

        int[] multipliers = {0, 2, 3, 4};
        int[] flowScales = {25, 50, 75, 100};
        int performanceIndex = Math.max(0, Math.min(1, prefs.getInt("lsfg_performance", 0)));
        int flowIndex = Math.max(0, Math.min(3, prefs.getInt("lsfg_flow", 1)));
        setEnvironment("PROTORE_LSFG_DLL", dll.getAbsolutePath());
        setEnvironment("PROTORE_LSFG_MULTIPLIER", Integer.toString(multipliers[multiplierIndex]));
        setEnvironment("PROTORE_LSFG_PERFORMANCE", performanceIndex == 0 ? "1" : "0");
        setEnvironment("PROTORE_LSFG_FLOW_SCALE", Float.toString(flowScales[flowIndex] / 100f));
    }

    private void setEnvironment(String key, String value) {
        try {
            Os.setenv(key, value, true);
        } catch (ErrnoException error) {
            android.util.Log.w("ProtoRE", "Cannot set launch option " + key + "; native default remains active", error);
        }
    }

    private void unsetEnvironment(String key) {
        try {
            Os.unsetenv(key);
        } catch (ErrnoException ignored) {
            // A new app process normally has no stale LSFG configuration.
        }
    }

    private void requestLsfgRefreshRate() {
        SharedPreferences prefs = getSharedPreferences("controls", MODE_PRIVATE);
        int multiplierIndex = prefs.getInt("lsfg_multiplier", 0);
        File base = getExternalFilesDir(null);
        File dll = base == null ? null : new File(base, "lossless/Lossless.dll");
        if (multiplierIndex <= 0 || multiplierIndex >= 4 || dll == null || !dll.isFile()) return;

        Display display = getWindowManager().getDefaultDisplay();
        float requested = 0f;
        if (Build.VERSION.SDK_INT >= 23) {
            for (Display.Mode mode : display.getSupportedModes()) {
                float rate = mode.getRefreshRate();
                if (rate >= 120f && (requested == 0f || rate < requested)) requested = rate;
            }
        }
        if (requested == 0f) {
            for (float rate : display.getSupportedRefreshRates()) {
                if (rate >= 120f && (requested == 0f || rate < requested)) requested = rate;
            }
        }
        if (requested > 0f) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.preferredRefreshRate = requested;
            getWindow().setAttributes(params);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == TouchControls.REQUEST_LSFG_DLL && resultCode == RESULT_OK && touchControls != null)
            touchControls.onLsfgFileSelected(data == null ? null : (Uri) data.getData());
    }

    /**
     * The engine runs once per process: a new start of the game gets a fresh process. SDL's onDestroy waits on the UI
     * thread for the game thread to return, which the engine's shutdown can make long enough for an ANR, so a
     * finishing activity ends the process before that.
     */
    @Override
    protected void onResume() {
        super.onResume();
        registerSystemBackCallback();
    }

    @Override
    protected void onPause() {
        unregisterSystemBackCallback();
        systemBackKeyDown = false;
        if (touchControls != null) touchControls.releaseInputs();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterSystemBackCallback();
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        runningGame=true;
        // The native side loads the bundled Vulkan driver (Turnip, on Adreno) from the extracted libraries.
        resetStaleTurnipFailureOnce();
        try {
            Os.setenv("PROTORE_NATIVE_LIB_DIR", getApplicationInfo().nativeLibraryDir, true);
        } catch (ErrnoException ignored) {
            // the system Vulkan driver is used
        }
        configureVulkanTestMode();
        configureGraphicsRecovery();
        configureAudio();
        configureStartupLogos();
        configureLsfg();
        super.onCreate(savedInstanceState);
        requestLsfgRefreshRate();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);  // no dimming while playing
        // On-screen controls above SDL's surface; they feed SDL keyboard and mouse input.
        touchControls = new TouchControls(this);
        addContentView(touchControls, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
