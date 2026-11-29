package com.protore.game;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class LauncherArchiveTest {
    public static void main(String[] args) throws Exception {
        testSavePackageRoundTrip();
        testSavePackageRejectsTraversal();
        testDriverArchiveFindsArm64Libraries();
        System.out.println("LauncherArchiveTest: PASS");
    }

    private static void testSavePackageRoundTrip() throws Exception {
        File root = Files.createTempDirectory("proto-save-source").toFile();
        File nested = new File(root, "profile/slot01.sav");
        nested.getParentFile().mkdirs();
        Files.write(nested.toPath(), "saved-game".getBytes(StandardCharsets.UTF_8));

        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        LauncherArchive.exportSavePackage(root, archive);
        File target = Files.createTempDirectory("proto-save-target").toFile();
        File stage = new File(target.getParentFile(), target.getName() + "-stage");
        int count = LauncherArchive.importSavePackage(
                new ByteArrayInputStream(archive.toByteArray()), target, stage);
        require(count == 1, "one save file imported");
        require("saved-game".equals(new String(Files.readAllBytes(
                new File(target, "profile/slot01.sav").toPath()), StandardCharsets.UTF_8)), "save data restored");

        LauncherArchive.importSaveFile(new ByteArrayInputStream("replacement".getBytes(StandardCharsets.UTF_8)),
                "slot01.sav", new File(target, "profile"));
        require("replacement".equals(new String(Files.readAllBytes(
                new File(target, "profile/slot01.sav").toPath()), StandardCharsets.UTF_8)), "single save replaces matching file");
        boolean rejected = false;
        try {
            LauncherArchive.importSaveFile(new ByteArrayInputStream(new byte[] {1}), "../outside.sav", target);
        } catch (java.io.IOException expected) {
            rejected = true;
        }
        require(rejected, "single save path traversal rejected");
    }

    private static void testSavePackageRejectsTraversal() throws Exception {
        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archive)) {
            zip.putNextEntry(new ZipEntry("../outside.sav"));
            zip.write(1);
            zip.closeEntry();
        }
        File root = Files.createTempDirectory("proto-save-slip").toFile();
        File stage = new File(root, "stage");
        boolean rejected = false;
        try {
            LauncherArchive.importSavePackage(new ByteArrayInputStream(archive.toByteArray()),
                    new File(root, "saves"), stage);
        } catch (java.io.IOException expected) {
            rejected = true;
        }
        require(rejected, "save ZIP traversal rejected");
        require(!new File(root, "outside.sav").exists(), "archive stays inside save root");
    }

    private static void testDriverArchiveFindsArm64Libraries() throws Exception {
        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archive)) {
            zip.putNextEntry(new ZipEntry("driver/arm64-v8a/libvulkan_freedreno.so"));
            zip.write(arm64Elf());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("driver/x86/libvulkan_x86.so"));
            zip.write(new byte[] {1, 2, 3, 4});
            zip.closeEntry();
        }
        File stage = Files.createTempDirectory("proto-driver-stage").toFile();
        List<LauncherArchive.DriverCandidate> found = LauncherArchive.extractDriverArchive(
                new ByteArrayInputStream(archive.toByteArray()), stage);
        require(found.size() == 1, "only ARM64 driver library recognized");
        require("libvulkan_freedreno.so".equals(found.get(0).fileName), "Vulkan driver filename retained");
        require(found.get(0).preferred(), "known Turnip driver preferred");
    }

    private static byte[] arm64Elf() {
        byte[] header = new byte[32];
        header[0] = 0x7f;
        header[1] = 'E';
        header[2] = 'L';
        header[3] = 'F';
        header[4] = 2;
        header[5] = 1;
        header[6] = 1;
        header[18] = (byte) 183;
        return header;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
