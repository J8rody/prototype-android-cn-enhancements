package com.protore.game;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class MultiArchiveImportTest {
    static int checks;
    interface Action{void run()throws Exception;}
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static void reject(Action action,String message)throws Exception{
        try{action.run();throw new AssertionError("expected rejection: "+message);}catch(IOException expected){checks++;}
    }
    static byte[] zip(Map<String,byte[]> files)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(bytes)){for(var item:files.entrySet()){zip.putNextEntry(new ZipEntry(item.getKey()));zip.write(item.getValue());zip.closeEntry();}}
        return bytes.toByteArray();
    }
    static Map<String,byte[]> game(String prefix){
        Map<String,byte[]> files=new LinkedHashMap<>();
        for(String name:GameArchiveImport.REQUIRED)files.put(prefix+name,("synthetic-"+name).getBytes(StandardCharsets.UTF_8));
        files.put(prefix+"art/hud/fixture.txt",new byte[]{1,2,3});return files;
    }
    static void basics()throws Exception{
        Path root=Files.createTempDirectory("proto-import-tests");
        check(MultiArchive.isPackage("TEST.ZIP")&&MultiArchive.isPackage("driver.7Z")&&MultiArchive.isPackage("save.RAR"),"three extensions case-insensitive");
        check(!MultiArchive.isPackage("driver.so")&&!MultiArchive.isPackage("save.sav"),"standalone driver and save keep separate paths");
        byte[] content=zip(game("多层/下载/Prototype/"));File previous=root.resolve("existing-game").toFile();previous.mkdir();Files.write(previous.toPath().resolve("keep"),new byte[]{9});
        File imported=GameArchiveImport.importPackage(new ByteArrayInputStream(content),root.resolve("games").toFile(),null);
        check(GameArchiveImport.missing(imported).isEmpty(),"nested folder detected from core files");
        check(imported.equals(root.resolve("games/Prototype").toFile()),"installed root is exactly parent/Prototype");
        check(new File(imported,"art/hud/fixture.txt").isFile()&&!new File(imported,"多层").exists(),"extra wrapper folders removed");
        check(Files.readAllBytes(previous.toPath().resolve("keep"))[0]==9,"existing game not touched");
        File direct=GameArchiveImport.importPackage(new ByteArrayInputStream(zip(game(""))),root.resolve("direct").toFile(),null);
        check(GameArchiveImport.missing(direct).isEmpty(),"root-level core files recognized");
        Map<String,byte[]> two=game("one/Prototype/");two.putAll(game("two/Prototype/"));
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(zip(two)),root.resolve("two").toFile(),null),"multiple games");
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(zip(Map.of("Prototype/readme.txt",new byte[]{1}))),root.resolve("incomplete").toFile(),null),"incomplete package");
        byte[] slip=zip(Map.of("../escape.txt",new byte[]{1}));
        File stage=root.resolve("slip").toFile();reject(()->MultiArchive.extract(new ByteArrayInputStream(slip),stage,1024,10,null),"parent traversal");
        check(!stage.exists()&&!root.resolve("escape.txt").toFile().exists(),"unsafe archive cleaned without outside writes");
        byte[] duplicate=zip(Map.of("File.txt",new byte[]{1},"file.TXT",new byte[]{2}));
        reject(()->MultiArchive.extract(new ByteArrayInputStream(duplicate),root.resolve("duplicate").toFile(),1024,10,null),"case collision");
        byte[] large=zip(Map.of("data.bin",new byte[1024]));reject(()->MultiArchive.extract(new ByteArrayInputStream(large),root.resolve("size").toFile(),10,10,null),"size limit");
        byte[] count=zip(Map.of("1",new byte[]{1},"2",new byte[]{2}));reject(()->MultiArchive.extract(new ByteArrayInputStream(count),root.resolve("count").toFile(),1024,1,null),"entry limit");
        reject(()->MultiArchive.extract(new ByteArrayInputStream(new byte[]{1,2,3}),root.resolve("unknown").toFile(),1024,10,null),"unknown format");
        reject(()->MultiArchive.extract(new ByteArrayInputStream(zip(Map.of())),root.resolve("empty").toFile(),1024,10,null),"empty package");
        for(boolean encrypted:new boolean[]{false,true}){
            MultiArchive.Reader reader=new MultiArchive.Reader(){
                boolean sent;
                public MultiArchive.Entry next(){if(sent)return null;sent=true;return new MultiArchive.Entry("unsafe",1,false,!encrypted,encrypted);}
                public int read(byte[] b){return -1;}
                public void close(){}
            };
            File target=root.resolve(encrypted?"encrypted":"link").toFile();target.mkdir();
            reject(()->MultiArchive.extractEntries(reader,target,1024,10,null),encrypted?"encrypted entry":"link entry");
            check(target.list().length==0,"special entry creates no output");
        }
        File stale=root.resolve("stale-games").toFile();stale.mkdir();File old=new File(stale,".import-interrupted");old.mkdir();Files.write(old.toPath().resolve("partial"),new byte[]{1});
        GameArchiveImport.importPackage(new ByteArrayInputStream(content),stale,null);
        check(Files.readAllBytes(old.toPath().resolve("partial"))[0]==1,"unrelated hidden folder is never cleaned");
        locationPolicy(root,content);
        progressPhases(root);
        MultiArchive.delete(root.toFile());
    }
    static void progressPhases(Path root)throws Exception{
        Map<String,byte[]> files=game("outer/Prototype/");
        long total=files.values().stream().mapToLong(data->data.length).sum();
        java.util.List<String> phases=new java.util.ArrayList<>();
        File parent=root.resolve("progress-phases").toFile();
        File installed=GameArchiveImport.importPackage(new ByteArrayInputStream(zip(files)),parent,(entry,bytes,count)->{
            phases.add(entry);
            if(entry.equals(GameArchiveImport.CHECKING)||entry.equals(GameArchiveImport.ARRANGING)){
                check(bytes==total&&count==files.size(),"phase retains actual extracted amount and count");
                check(!GameArchiveImport.destination(parent).exists(),"phase update precedes final publication");
            }
        });
        int extracted=phases.indexOf("解压完成"),checking=phases.indexOf(GameArchiveImport.CHECKING),arranging=phases.indexOf(GameArchiveImport.ARRANGING);
        check(extracted>=0&&checking>extracted&&arranging>checking,"extraction, validation and arrangement reported in order");
        check(phases.get(phases.size()-1).equals(GameArchiveImport.ARRANGING)&&GameArchiveImport.missing(installed).isEmpty(),"import returns complete only after arrangement");
        check(phases.stream().anyMatch(name->name.startsWith("outer/Prototype/")),"current extracting file reported");
        phases.clear();
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(zip(Map.of("readme.txt",new byte[]{1}))),
                root.resolve("progress-invalid").toFile(),(entry,bytes,count)->phases.add(entry)),"invalid game after extraction");
        check(phases.contains(GameArchiveImport.CHECKING)&&!phases.contains(GameArchiveImport.ARRANGING),"validation failure cannot report final arrangement");
    }
    static void locationPolicy(Path root,byte[] content)throws Exception{
        File parent=root.resolve("custom/Games").toFile();parent.mkdirs();
        check(GameArchiveImport.selectedParent(parent).equals(parent.getCanonicalFile()),"custom parent retained");
        File selected=new File(parent,"Prototype");selected.mkdir();
        check(GameArchiveImport.selectedParent(selected).equals(parent.getCanonicalFile()),"selecting Prototype avoids double nesting");
        check(GameArchiveImport.destination(parent).equals(selected),"parent maps to simple target");
        check(GameArchiveImport.inspect(selected)==GameArchiveImport.TargetState.OCCUPIED,"empty directory blocks import");
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),parent,null),"empty target not replaced");
        check(selected.isDirectory()&&selected.list().length==0,"empty existing directory preserved");
        reject(()->GameArchiveImport.selectedParent(root.resolve("missing-parent").toFile()),"invalid chosen parent");

        File existingParent=root.resolve("games").toFile();File complete=GameArchiveImport.destination(existingParent);
        byte[] before=Files.readAllBytes(new File(complete,"art.rcf").toPath());
        check(GameArchiveImport.inspect(complete)==GameArchiveImport.TargetState.COMPLETE,"existing complete game reusable");
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),existingParent,null),"complete target never overwritten");
        check(Arrays.equals(before,Files.readAllBytes(new File(complete,"art.rcf").toPath())),"existing core data unchanged");

        File occupiedParent=root.resolve("occupied").toFile();occupiedParent.mkdir();
        File occupied=GameArchiveImport.destination(occupiedParent);occupied.mkdir();
        Files.write(new File(occupied,"personal.txt").toPath(),new byte[]{42});
        check(GameArchiveImport.inspect(occupied)==GameArchiveImport.TargetState.OCCUPIED,"incomplete target occupied");
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),occupiedParent,null),"incomplete target never overwritten");
        check(Files.readAllBytes(new File(occupied,"personal.txt").toPath())[0]==42,"unrelated content preserved");

        File fileParent=root.resolve("file-target").toFile();fileParent.mkdir();
        File file=GameArchiveImport.destination(fileParent);Files.write(file.toPath(),new byte[]{7});
        check(GameArchiveImport.inspect(file)==GameArchiveImport.TargetState.OCCUPIED,"file target occupied");
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),fileParent,null),"file target preserved");
        check(Files.readAllBytes(file.toPath())[0]==7,"file bytes unchanged");

        File lateParent=root.resolve("late-target").toFile();lateParent.mkdir();
        File late=GameArchiveImport.destination(lateParent);
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),lateParent,(entry,bytes,count)->{
            if(!late.exists()){
                late.mkdir();
                try{Files.write(new File(late,"late.txt").toPath(),new byte[]{8});}catch(IOException e){throw new java.io.UncheckedIOException(e);}
            }
        }),"target appearing during extraction not replaced");
        check(Files.readAllBytes(new File(late,"late.txt").toPath())[0]==8,"late target content preserved");

        File nestedParent=root.resolve("competing-import").toFile();nestedParent.mkdir();
        boolean[] launched={false};
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),nestedParent,(entry,bytes,count)->{
            if(!launched[0]){
                launched[0]=true;
                try{GameArchiveImport.importPackage(new ByteArrayInputStream(content),nestedParent,null);}
                catch(IOException e){throw new java.io.UncheckedIOException(e);}
            }
        }),"competing import winner not replaced");
        check(GameArchiveImport.inspect(GameArchiveImport.destination(nestedParent))==GameArchiveImport.TargetState.COMPLETE,"competing winner remains valid");

        File failedParent=root.resolve("failed-extraction").toFile();
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(new byte[]{1,2,3}),failedParent,null),"bad input cleanup");
        check(failedParent.isDirectory()&&failedParent.list().length==0,"failed import leaves no target or temporary files");
        check(!root.resolve("incomplete/Prototype").toFile().exists()&&!root.resolve("two/Prototype").toFile().exists(),"validation failures never create game target");

        File legacyParent=root.resolve("legacy").toFile();legacyParent.mkdir();
        File legacy=new File(legacyParent,"Prototype-previous-uuid");legacy.mkdir();
        Files.write(new File(legacy,"keep.sav").toPath(),new byte[]{11});
        GameArchiveImport.importPackage(new ByteArrayInputStream(content),legacyParent,null);
        check(Files.readAllBytes(new File(legacy,"keep.sav").toPath())[0]==11,"legacy UUID game directory untouched");
        try(var paths=Files.walk(root)){check(paths.noneMatch(p->p.getFileName().toString().startsWith(".protore-game-import-")),"all owned temporary directories cleaned");}

        // Windows requires Developer Mode or link privilege; disclose a skipped link test.
        Path symlinkParent=root.resolve("symlink-target");Files.createDirectory(symlinkParent);
        Path target=symlinkParent.resolve("Prototype");
        try{
            Files.createSymbolicLink(target,complete.toPath());
            check(GameArchiveImport.inspect(target.toFile())==GameArchiveImport.TargetState.OCCUPIED,"symbolic link target blocked");
            reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(content),symlinkParent.toFile(),null),"symbolic link never followed for import");
            check(Arrays.equals(before,Files.readAllBytes(new File(complete,"art.rcf").toPath())),"symlink destination data retained");
            Files.delete(target);
        }catch(java.nio.file.FileSystemException e){System.out.println("SKIP symbolic link creation: "+e.getReason());}
    }
    static void formats(Path fixtures,Path output)throws Exception{
        Files.createDirectories(output);String version=NativeArchive.version();check(version.startsWith("libarchive "),"actual JNI library loaded");
        System.out.println("HOST NATIVE: "+version);
        for(String format:new String[]{"zip","7z","rar"}){
            File games=output.resolve("games-"+format).toFile();File installed;
            try(InputStream in=Files.newInputStream(fixtures.resolve("game."+format))){installed=GameArchiveImport.importPackage(in,games,null);}
            check(GameArchiveImport.missing(installed).isEmpty(),format+" game root recognized");
            check(Files.readString(installed.toPath().resolve("proto_uv.dat")).equals("synthetic-proto_uv.dat"),format+" game payload exact");
            check(new File(installed,"art/hud/example.txt").isFile(),format+" nested data preserved");
            File driver=output.resolve("driver-"+format).toFile();
            try(InputStream in=Files.newInputStream(fixtures.resolve("driver."+format))){
                var candidates=LauncherArchive.extractDriverArchive(in,driver);
                check(candidates.size()==1&&candidates.get(0).fileName.equals("libvulkan_test.so"),format+" ARM64 driver selected");
                check(LauncherArchive.isArm64Elf(candidates.get(0).file),format+" extracted ELF checked");
            }
            File saves=output.resolve("saves-"+format).toFile();saves.mkdir();Files.write(new File(saves,"untouched.sav").toPath(),new byte[]{4});
            try(InputStream in=Files.newInputStream(fixtures.resolve("save."+format))){
                int files=LauncherArchive.importSavePackage(in,saves,output.resolve("save-stage-"+format).toFile());
                check(files==2,format+" two saves imported");
                check(Files.readString(new File(saves,"Prototype/profile/slot01.sav").toPath()).equals("test-save-content"),format+" save payload exact");
                check(new File(saves,"untouched.sav").isFile(),format+" unrelated saves retained");
            }
        }
        for(String name:new String[]{"test_read_format_rar5_stored.rar","test_read_format_rar5_compressed.rar"}){
            File target=output.resolve(name+"-output").toFile();
            try(InputStream in=Files.newInputStream(fixtures.resolve(name))){
                check(MultiArchive.extract(in,target,64L<<20,100,null)>0,"real upstream RAR5 fixture decoded: "+name);
            }
        }
        byte[] broken=Files.readAllBytes(fixtures.resolve("game.7z"));
        reject(()->GameArchiveImport.importPackage(new ByteArrayInputStream(Arrays.copyOf(broken,broken.length/2)),output.resolve("broken-games").toFile(),null),"truncated 7z rejected");
        try(var files=Files.walk(output)){check(files.noneMatch(p->p.getFileName().toString().endsWith(".archive")),"native spool files cleaned");}
    }
    public static void main(String[] args)throws Exception{
        basics();boolean nativeFormats=args.length==2;if(nativeFormats)formats(Path.of(args[0]),Path.of(args[1]));
        System.out.println("PASS: "+checks+" multi-format import assertions; actual JNI 7z/RAR="+nativeFormats+"; Android activity not executed");
    }
}
