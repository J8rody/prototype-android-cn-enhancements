package com.protore.game;

import android.content.Context;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Gamma option persistence and DXVK config merge contract using the production launcher path. */
public final class TouchControlsGammaConfigTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static Object get(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
    private static TouchControls isolatedControls(File directory) throws Exception {
        Context context = new Context() {
            @Override public File getExternalFilesDir(String type) { return directory; }
            @Override public File getFilesDir() { return directory; }
        };
        return new TouchControls(context);
    }

    private static TouchControls controlsWithGammaPreference(File directory, int savedIndex, int version) {
        Context context = new Context() {
            @Override public File getExternalFilesDir(String type) { return directory; }
            @Override public File getFilesDir() { return directory; }
        };
        context.getSharedPreferences("controls", 0).edit()
                .putInt("output_gamma", savedIndex).putInt("output_gamma_range_version", version).apply();
        return new TouchControls(context);
    }

    private static AdaptiveSettingsPanel testPanel() {
        return new AdaptiveSettingsPanel(1, new AdaptiveSettingsPanel.Host() {
            public AdaptiveSettingsPanel.Option[] general() { return new AdaptiveSettingsPanel.Option[0]; }
            public AdaptiveSettingsPanel.Option[] touch() { return new AdaptiveSettingsPanel.Option[0]; }
            public void change(AdaptiveSettingsPanel.Option option, int index) { }
            public void close() { }
            public void restart() { }
            public void editLayout() { }
            public void support() { }
            public boolean restartNeeded() { return false; }
            public String credit() { return ""; }
        });
    }
    private static void gammaChoices() throws Exception {
        TouchControls controls = isolatedControls(Files.createTempDirectory("gamma-choices").toFile());
        AdaptiveSettingsPanel.Option[] settings = (AdaptiveSettingsPanel.Option[])get(controls, "settings");
        AdaptiveSettingsPanel.Option gamma = null;
        for (AdaptiveSettingsPanel.Option option : settings)
            if (option.key().equals("output_gamma")) gamma = option;
        check(gamma != null, "gamma is an actual general setting");
        check(gamma.needsRestart(), "gamma requests restart to recreate DXVK swapchain");
        check(gamma.choices().length == 251, "gamma slider offers every integer percent from 50 through 300");
        check(gamma.choices()[0].equals("50%") && gamma.choices()[50].equals("100%")
                && gamma.choices()[250].equals("300%"), "gamma endpoints and neutral value are represented exactly");
        check(gamma.index() == 50, "new installs default to the exact neutral gamma value");

        try {
            Method title = AdaptiveSettingsPanel.class.getDeclaredMethod("title", AdaptiveSettingsPanel.Option.class);
            title.setAccessible(true);
            check(title.invoke(testPanel(), gamma).equals("伽马值"), "gamma title is only the setting name");
            Method description = AdaptiveSettingsPanel.class.getDeclaredMethod("description", AdaptiveSettingsPanel.Option.class);
            description.setAccessible(true);
            check(description.invoke(testPanel(), gamma).equals("重启生效"), "gamma explanation is removed while restart state remains visible");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("gamma label contract can be inspected", e);
        }
    }

    private static void preferenceMigration() throws Exception {
        int[] oldIndices = {0, 1, 2, 3, 4};
        int[] expectedNewIndices = {30, 40, 50, 60, 70};
        for (int i = 0; i < oldIndices.length; i++) {
            TouchControls controls = controlsWithGammaPreference(
                    Files.createTempDirectory("gamma-migration").toFile(), oldIndices[i], 0);
            AdaptiveSettingsPanel.Option[] settings = (AdaptiveSettingsPanel.Option[])get(controls, "settings");
            AdaptiveSettingsPanel.Option gamma = null;
            for (AdaptiveSettingsPanel.Option option : settings)
                if (option.key().equals("output_gamma")) gamma = option;
            check(gamma.index() == expectedNewIndices[i], "legacy gamma index " + oldIndices[i] + " keeps its percentage");
        }
        TouchControls current = controlsWithGammaPreference(
                Files.createTempDirectory("gamma-current").toFile(), 200, 1);
        AdaptiveSettingsPanel.Option[] settings = (AdaptiveSettingsPanel.Option[])get(current, "settings");
        for (AdaptiveSettingsPanel.Option option : settings)
            if (option.key().equals("output_gamma"))
                check(option.index() == 200, "new-range gamma preference is not migrated twice");
    }
    private static String merge(String existing, int gamma) throws Exception {
        Method method = TouchControls.class.getDeclaredMethod("withOutputGamma", String.class, int.class);
        method.setAccessible(true);
        return (String)method.invoke(null, existing, gamma);
    }
    private static void mergeConfig() throws Exception {
        check(merge("", 100).isEmpty(), "neutral default does not inject DXVK config");
        check(merge("d3d9.maxFrameRate = 60", 100).equals("d3d9.maxFrameRate = 60"),
                "neutral gamma preserves unrelated DXVK options verbatim");
        check(merge("d3d9.maxFrameRate = 60, d3d9.outputGamma = 80", 120)
                        .equals("d3d9.maxFrameRate = 60, d3d9.outputGamma = 120"),
                "changing gamma replaces its previous setting and preserves frame rate");
        check(merge("d3d9.outputgamma=80; d3d9.outputGamma = 90, d3d9.presentInterval=1", 100)
                        .equals("d3d9.presentInterval=1"),
                "neutral gamma removes duplicate case-insensitive gamma tokens from either separator");
        check(merge("d3d9.maxFrameRate = 60", 80)
                        .equals("d3d9.maxFrameRate = 60, d3d9.outputGamma = 80"),
                "non-neutral gamma appends exactly one DXVK option");
    }
    private static void configRoundTrip() throws Exception {
        File directory = Files.createTempDirectory("gamma-config").toFile();
        File ini = new File(directory, "protore.ini");
        String original = "custom_option = keep me\n" +
                "dxvk_config = d3d9.maxFrameRate = 60, d3d9.outputGamma = 80, d3d9.outputgamma=90\n";
        Files.write(ini.toPath(), original.getBytes(StandardCharsets.UTF_8));
        TouchControls controls = isolatedControls(directory);
        SettingsTestDriver.category(controls, 0);
        SettingsTestDriver.choose(controls, "output_gamma", 250);
        String selected = new String(Files.readAllBytes(ini.toPath()), StandardCharsets.UTF_8);
        check(selected.contains("custom_option = keep me"), "rewriting engine settings preserves unrelated INI lines");
        check(selected.contains("d3d9.maxFrameRate = 60"), "gamma update preserves existing DXVK frame-rate setting");
        check(selected.contains("d3d9.outputGamma = 300"), "maximum gamma is written for the native DXVK reader");
        check(selected.indexOf("d3d9.outputGamma") == selected.lastIndexOf("d3d9.outputGamma"),
                "gamma update leaves one effective DXVK gamma key");
        check(!selected.contains("output_gamma ="), "launcher gamma key is not emitted as an unsupported engine key");
        SettingsTestDriver.choose(controls, "output_gamma", 50);
        String neutral = new String(Files.readAllBytes(ini.toPath()), StandardCharsets.UTF_8);
        check(!neutral.toLowerCase().contains("d3d9.outputgamma"), "returning to 100 percent removes the override");
        check(neutral.contains("d3d9.maxFrameRate = 60"), "returning to neutral still preserves other DXVK settings");
    }
    public static void main(String[] args) throws Exception {
        gammaChoices();
        preferenceMigration();
        mergeConfig();
        configRoundTrip();
        System.out.println("PASS: " + checks + " gamma setting/config persistence assertions");
    }
}
