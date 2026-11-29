package com.protore.game;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class LauncherArchive {
    private static final int BUFFER_SIZE = 1 << 16;
    private static final int MAX_ENTRIES = 10000;
    private static final long MAX_DRIVER_ARCHIVE_BYTES = 768L << 20;
    private static final long MAX_DRIVER_LIBRARY_BYTES = 384L << 20;
    private static final long MAX_SAVE_ARCHIVE_BYTES = 2L << 30;

    static final class DriverCandidate {
        final String archivePath;
        final String fileName;
        final File file;

        DriverCandidate(String archivePath, String fileName, File file) {
            this.archivePath = archivePath;
            this.fileName = fileName;
            this.file = file;
        }

        boolean preferred() {
            String lower = fileName.toLowerCase(java.util.Locale.ROOT);
            return lower.equals("libvulkan_freedreno.so")
                    || lower.equals("libvulkan_freedreno_next.so")
                    || lower.startsWith("libvulkan_");
        }
    }

    private LauncherArchive() {}

    static List<DriverCandidate> extractDriverArchive(InputStream input, File outputDirectory) throws IOException {
        prepareEmptyDirectory(outputDirectory);
        File unpacked=new File(outputDirectory,"unpacked");
        List<DriverCandidate> found=new ArrayList<>();
        Set<String> names=new HashSet<>();
        try {
            MultiArchive.extract(input,unpacked,MAX_DRIVER_ARCHIVE_BYTES,MAX_ENTRIES,null);
            List<File> files=new ArrayList<>();collectSaveFiles(unpacked,files);
            for(File file:files){
                String name=file.getName();
                if(!name.toLowerCase(java.util.Locale.ROOT).endsWith(".so")||!isArm64Elf(file))continue;
                if(file.length()>MAX_DRIVER_LIBRARY_BYTES)throw new IOException("驱动库文件超过大小限制");
                if(!names.add(name.toLowerCase(java.util.Locale.ROOT)))continue;
                File target=new File(outputDirectory,name);copyFile(file,target);
                found.add(new DriverCandidate(unpacked.toPath().relativize(file.toPath()).toString(),name,target));
            }
            if(found.isEmpty())throw new IOException("压缩包中没有可用的 ARM64 驱动库（.so）");
            Collections.sort(found,Comparator.comparing((DriverCandidate c)->!c.preferred())
                    .thenComparing(c->c.fileName.toLowerCase(java.util.Locale.ROOT)));
            return found;
        } catch(IOException|RuntimeException e){
            deleteTree(outputDirectory);throw e;
        } finally {deleteTree(unpacked);}
    }

    static List<DriverCandidate> importDriverLibrary(InputStream input, String name, File outputDirectory)
            throws IOException {
        prepareEmptyDirectory(outputDirectory);
        String fileName = baseName(name == null ? "" : name.replace('\\', '/'));
        if (!fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".so"))
            throw new IOException("请选择 .so 驱动库或 ZIP 压缩包");
        File destination = new File(outputDirectory, fileName);
        try (InputStream in = new BufferedInputStream(input); OutputStream out = new BufferedOutputStream(
                new FileOutputStream(destination))) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                total += n;
                if (total > MAX_DRIVER_LIBRARY_BYTES) throw new IOException("驱动库文件超过大小限制");
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            deleteTree(outputDirectory);
            throw e;
        }
        if (!isArm64Elf(destination)) {
            deleteTree(outputDirectory);
            throw new IOException("驱动库不是兼容的 ARM64 ELF 文件");
        }
        List<DriverCandidate> result = new ArrayList<>();
        result.add(new DriverCandidate(fileName, fileName, destination));
        return result;
    }

    static void exportSavePackage(File sourceDirectory, OutputStream output) throws IOException {
        if (sourceDirectory == null || !sourceDirectory.isDirectory())
            throw new IOException("尚未生成游戏存档");
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(output), StandardCharsets.UTF_8)) {
            int[] entries = {0};
            long[] bytes = {0};
            addTreeToZip(sourceDirectory, sourceDirectory, zip, entries, bytes);
            if (entries[0] == 0) throw new IOException("存档目录为空");
        }
    }

    static int importSavePackage(InputStream input, File targetDirectory, File stagingDirectory) throws IOException {
        deleteTree(stagingDirectory);
        try {
            int files=MultiArchive.extract(input,stagingDirectory,MAX_SAVE_ARCHIVE_BYTES,MAX_ENTRIES,null);
            if(!targetDirectory.isDirectory()&&!targetDirectory.mkdirs())throw new IOException("无法创建游戏存档目录");
            copyTree(stagingDirectory,stagingDirectory,targetDirectory);
            return files;
        } finally {deleteTree(stagingDirectory);}
    }

    static void importSaveFile(InputStream input, String fileName, File targetDirectory) throws IOException {
        String safeName = safeRelativePath(fileName);
        if (safeName == null || safeName.indexOf('/') >= 0) throw new IOException("存档文件名不可用");
        if (!targetDirectory.isDirectory() && !targetDirectory.mkdirs()) throw new IOException("无法创建游戏存档目录");
        File destination = checkedChild(targetDirectory, safeName);
        File temporary = new File(targetDirectory, safeName + ".importing");
        try (InputStream in = new BufferedInputStream(input); OutputStream out = new BufferedOutputStream(
                new FileOutputStream(temporary))) {
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                total += n;
                if (total > MAX_SAVE_ARCHIVE_BYTES) throw new IOException("存档文件超过大小限制");
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            temporary.delete();
            throw e;
        }
        try {
            Files.move(temporary.toPath(), destination.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            temporary.delete();
            throw e;
        }
    }

    static List<File> listSaveFiles(File directory) {
        List<File> files = new ArrayList<>();
        collectSaveFiles(directory, files);
        Collections.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return files;
    }

    static void syncDriverLibraries(File sourceDirectory, File privateDirectory, String mainLibrary) throws IOException {
        if (sourceDirectory == null || privateDirectory == null) throw new IOException("驱动目录不可用");
        if (!sourceDirectory.isDirectory()) throw new IOException("没有已导入的驱动库");
        File[] source = sourceDirectory.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".so"));
        if (source == null || source.length == 0) throw new IOException("没有已导入的驱动库");
        if (!privateDirectory.isDirectory() && !privateDirectory.mkdirs()) throw new IOException("无法准备驱动目录");
        Set<String> keep = new HashSet<>();
        for (File file : source) {
            if (!file.isFile() || !isArm64Elf(file)) continue;
            keep.add(file.getName());
            File target = new File(privateDirectory, file.getName());
            if (target.exists() && target.length() == file.length() && target.lastModified() >= file.lastModified())
                continue;
            copyFile(file, target);
        }
        File[] installed = privateDirectory.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".so"));
        if (installed != null) {
            for (File file : installed) if (!keep.contains(file.getName())) file.delete();
        }
        File selected = new File(privateDirectory, mainLibrary == null ? "" : mainLibrary);
        if (!selected.isFile() || !isArm64Elf(selected)) throw new IOException("所选驱动库不可用");
    }

    static void clearDriverLibraries(File directory) {
        if (directory == null) return;
        File[] files = directory.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".so"));
        if (files != null) for (File file : files) file.delete();
    }

    static String safeRelativePath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.startsWith("\\") || path.indexOf(':') >= 0)
            return null;
        String normalized = path.replace('\\', '/');
        String[] parts = normalized.split("/");
        List<String> safe = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) return null;
            safe.add(part);
        }
        return safe.isEmpty() ? null : String.join("/", safe);
    }

    static boolean isArm64Elf(File file) {
        byte[] header = new byte[20];
        try (InputStream in = new FileInputStream(file)) {
            int at = 0;
            while (at < header.length) {
                int n = in.read(header, at, header.length - at);
                if (n < 0) return false;
                at += n;
            }
        } catch (IOException e) {
            return false;
        }
        int machine = (header[18] & 0xff) | ((header[19] & 0xff) << 8);
        return header[0] == 0x7f && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                && header[4] == 2 && header[5] == 1 && machine == 183;
    }

    private static void addTreeToZip(File root, File node, ZipOutputStream zip, int[] entries, long[] bytes)
            throws IOException {
        if (Files.isSymbolicLink(node.toPath())) return;
        File[] children = node.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath())) continue;
            if (child.isDirectory()) {
                addTreeToZip(root, child, zip, entries, bytes);
                continue;
            }
            if (!child.isFile()) continue;
            String relative;
            try {
                relative = root.toPath().relativize(child.toPath()).toString().replace(File.separatorChar, '/');
            } catch (IllegalArgumentException e) {
                continue;
            }
            relative = safeRelativePath(relative);
            if (relative == null) continue;
            if (++entries[0] > MAX_ENTRIES) throw new IOException("存档文件数量过多");
            bytes[0] += child.length();
            if (bytes[0] > MAX_SAVE_ARCHIVE_BYTES) throw new IOException("存档目录超过大小限制");
            zip.putNextEntry(new ZipEntry(relative));
            try (InputStream in = new BufferedInputStream(new FileInputStream(child))) {
                byte[] buffer = new byte[BUFFER_SIZE];
                for (int n; (n = in.read(buffer)) != -1;) zip.write(buffer, 0, n);
            }
            zip.closeEntry();
        }
    }

    private static void collectSaveFiles(File node, List<File> files) {
        if (node == null || !node.isDirectory() || Files.isSymbolicLink(node.toPath())) return;
        File[] children = node.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath())) continue;
            if (child.isDirectory()) collectSaveFiles(child, files);
            else if (child.isFile()) files.add(child);
        }
    }

    private static void copyTree(File root, File node, File targetRoot) throws IOException {
        if (Files.isSymbolicLink(node.toPath())) return;
        File[] children = node.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (Files.isSymbolicLink(child.toPath())) continue;
            String relative;
            try {
                relative = root.toPath().relativize(child.toPath()).toString();
            } catch (IllegalArgumentException e) {
                throw new IOException("存档路径不可用", e);
            }
            File destination = checkedChild(targetRoot, relative);
            if (child.isDirectory()) {
                if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("无法创建存档目录");
                copyTree(root, child, targetRoot);
            } else if (child.isFile()) {
                File parent = destination.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("无法创建存档目录");
                copyFile(child, destination);
            }
        }
    }

    private static File checkedChild(File root, String relative) throws IOException {
        String safe = safeRelativePath(relative);
        if (safe == null) throw new IOException("文件路径不可用");
        File rootCanonical = root.getCanonicalFile();
        File child = new File(rootCanonical, safe).getCanonicalFile();
        String prefix = rootCanonical.getPath() + File.separator;
        if (!child.getPath().startsWith(prefix)) throw new IOException("文件路径越界");
        return child;
    }

    private static String baseName(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static void prepareEmptyDirectory(File directory) throws IOException {
        if (directory == null) throw new IOException("目标目录不可用");
        deleteTree(directory);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("无法准备临时目录");
    }

    private static void copyFile(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("无法创建文件目录");
        try (InputStream in = new BufferedInputStream(new FileInputStream(source));
                OutputStream out = new BufferedOutputStream(new FileOutputStream(destination))) {
            byte[] buffer = new byte[BUFFER_SIZE];
            for (int n; (n = in.read(buffer)) != -1;) out.write(buffer, 0, n);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        file.delete();
    }
}
