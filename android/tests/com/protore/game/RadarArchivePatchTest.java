package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Real filesystem tests of production RCF transactions; expected layouts come from prior delivered GFXs. */
public final class RadarArchivePatchTest {
    private static int checks;
    private static Path root,fixture;
    private static byte[] original,left,right;
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private interface Action{void run()throws Exception;}
    private static void reject(Action action,String message)throws Exception{
        try{action.run();throw new AssertionError("expected rejection: "+message);}catch(IOException expected){checks++;}
    }
    private static File game(String name)throws IOException{
        Path dir=root.resolve(name);Files.createDirectories(dir);Files.copy(fixture,dir.resolve("art.rcf"));return dir.toFile();
    }
    private static File art(File dir){return new File(dir,"art.rcf");}
    private static byte[] bytes(File dir)throws IOException{return Files.readAllBytes(art(dir).toPath());}
    private static File backup(File dir)throws IOException{
        try(var files=Files.list(dir.toPath())){return files.filter(p->p.getFileName().toString().endsWith(".backup")).findFirst().orElseThrow().toFile();}
    }
    private static byte[] hud(File dir)throws IOException{
        try(RandomAccessFile file=new RandomAccessFile(art(dir),"r")){
            byte[] head=new byte[60];file.readFully(head);long table=RadarHudLayout.u32(head,36),count=RadarHudLayout.u32(head,56);
            for(int i=0;i<count;i++){
                byte[] entry=new byte[12];file.seek(table+i*12);file.readFully(entry);
                // Fixed target hash from the independent Python fixture.
                if(RadarHudLayout.u32(entry,0)==0x11196258L){
                    byte[] data=new byte[(int)RadarHudLayout.u32(entry,8)];file.seek(RadarHudLayout.u32(entry,4));file.readFully(data);return data;
                }
            }throw new IOException("test fixture target missing");
        }
    }
    private static void cleanTemps(File dir)throws IOException{
        try(var files=Files.list(dir.toPath())){check(files.noneMatch(p->p.getFileName().toString().endsWith(".tmp")),"no temporary file leaked");}
    }
    private static void mutate(File file,long at,int value)throws IOException{
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")){out.seek(at);out.write(value);}
    }
    private static void put(File file,long at,long value)throws IOException{
        byte[] raw=new byte[4];RadarHudLayout.put(raw,0,value,4);
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")){out.seek(at);out.write(raw);}
    }
    private static void testHud(File dir,byte[] hud)throws IOException{
        byte[] data=bytes(dir);int record=-1;
        for(int i=0;i<3;i++)if(RadarHudLayout.u32(data,2048+i*12)==0x11196258L)record=2048+i*12;
        try(RandomAccessFile out=new RandomAccessFile(art(dir),"rw")){
            long at=(out.length()+2047)&~2047L;out.seek(at);out.write(hud);
            byte[] fields=new byte[8];RadarHudLayout.put(fields,0,at,4);RadarHudLayout.put(fields,4,hud.length,4);out.seek(record+4);out.write(fields);
        }
    }
    private static void transactions()throws Exception{
        File dir=game("switch");byte[] before=bytes(dir);
        check(!RadarArchivePatch.apply(dir,0,null).changed,"default does not change archive");
        check(Arrays.equals(before,bytes(dir)),"default byte identity");
        check(dir.list().length==1,"default creates no lock or backup");
        check(RadarArchivePatch.apply(dir,1,null).changed,"left applied");
        check(Arrays.equals(hud(dir),left),"actual member matches previously delivered left GFX");
        byte[] savedBackup=Files.readAllBytes(backup(dir).toPath());check(savedBackup.length<original.length+256,"backup is only HUD and restoration metadata");
        byte[] saved=bytes(dir);long modified=art(dir).lastModified();
        check(!RadarArchivePatch.apply(dir,1,null).changed,"same choice is a no-op");
        check(Arrays.equals(saved,bytes(dir))&&modified==art(dir).lastModified(),"same choice does not rewrite RCF");
        for(int n=0;n<8;n++){
            check(RadarArchivePatch.apply(dir,2,null).changed,"switch right");
            check(Arrays.equals(hud(dir),right),"right matches previously delivered GFX");
            check(art(dir).length()<before.length+right.length+2048,"repeated switching does not grow archive");
            check(RadarArchivePatch.apply(dir,1,null).changed,"switch left");
        }
        check(Arrays.equals(Files.readAllBytes(backup(dir).toPath()),savedBackup),"first backup is never overwritten by switches");
        check(RadarArchivePatch.apply(dir,0,null).changed,"restore original");
        check(Arrays.equals(before,bytes(dir)),"restoration returns exact initial archive, including size");
        check(!RadarArchivePatch.apply(dir,0,null).changed,"repeat restore no-op");cleanTemps(dir);
    }
    private static void failures()throws Exception{
        File unknown=game("unknown");byte[] data=bytes(unknown);mutate(art(unknown),8192+100,123);byte[] modified=bytes(unknown);
        reject(()->RadarArchivePatch.apply(unknown,1,null),"unknown HUD");
        check(Arrays.equals(modified,bytes(unknown)),"unsupported HUD not overwritten");
        check(unknown.listFiles((d,n)->n.endsWith(".backup")).length==0,"no backup of unsupported HUD");
        check(!RadarArchivePatch.apply(unknown,0,null).changed,"keep unknown HUD without backup");
        File bad=game("header");mutate(art(bad),0,0);byte[] before=bytes(bad);
        reject(()->RadarArchivePatch.apply(bad,2,null),"bad header");check(Arrays.equals(before,bytes(bad)),"header failure unchanged");
        File version=game("version");mutate(art(version),32,3);reject(()->RadarArchivePatch.apply(version,1,null),"unsupported version");
        File bounds=game("bounds");put(art(bounds),2048+4,0xfffffff0L);reject(()->RadarArchivePatch.apply(bounds,1,null),"member bounds");
        File overlap=game("overlap");byte[] f=bytes(overlap);long targetOffset=0;
        for(int i=0;i<3;i++)if(RadarHudLayout.u32(f,2048+i*12)==0x11196258L)targetOffset=RadarHudLayout.u32(f,2048+i*12+4);
        for(int i=0;i<3;i++)if(RadarHudLayout.u32(f,2048+i*12)!=0x11196258L){put(art(overlap),2048+i*12+4,targetOffset);break;}
        reject(()->RadarArchivePatch.apply(overlap,1,null),"overlapping resource");
        File corrupt=game("corrupt-backup");RadarArchivePatch.apply(corrupt,1,null);before=bytes(corrupt);
        mutate(backup(corrupt),25,33);reject(()->RadarArchivePatch.apply(corrupt,2,null),"corrupt backup");
        check(Arrays.equals(before,bytes(corrupt)),"corrupt backup cannot modify RCF");
        File commit=game("commit-failure");before=bytes(commit);
        reject(()->RadarArchivePatch.apply(commit,2,null,(s,t)->{throw new IOException("simulated atomic replace unsupported");}),"atomic commit failure");
        check(Arrays.equals(before,bytes(commit)),"failed commit leaves full source byte-identical");cleanTemps(commit);
        check(RadarArchivePatch.apply(commit,2,null).changed,"retry after failed commit works");check(Arrays.equals(hud(commit),right),"retry member exact");
        RadarArchivePatch.apply(commit,0,null);check(Arrays.equals(before,bytes(commit)),"failed commit backup restores initial file");
        File lock=game("lock");before=bytes(lock);
        try(RandomAccessFile l=new RandomAccessFile(new File(lock,".protore-radar.lock"),"rw");FileLock held=l.getChannel().lock()){
            check(held.isValid(),"test holds real filesystem lock");reject(()->RadarArchivePatch.apply(lock,1,null),"concurrent writer");
        }check(Arrays.equals(before,bytes(lock)),"lock contention unchanged");
        File concurrent=game("external-modify");
        reject(()->RadarArchivePatch.apply(concurrent,1,message->{
            if(message.contains("正在保存"))try{mutate(art(concurrent),art(concurrent).length()-1,7);}catch(IOException e){throw new RuntimeException(e);}
        }),"external edit before commit");
        check(Arrays.equals(hud(concurrent),original),"external edit aborts HUD replacement");cleanTemps(concurrent);
        File invalid=game("invalid-mode");reject(()->RadarArchivePatch.apply(invalid,3,null),"bad mode");
        File stale=game("stale-copy");Files.write(stale.toPath().resolve(".protore-radar-art-interrupted.tmp"),new byte[4096]);
        check(RadarArchivePatch.apply(stale,1,null).changed,"restart after abandoned temp succeeds");cleanTemps(stale);
        File interrupted=game("copy-interruption");before=bytes(interrupted);
        try{
            RadarArchivePatch.apply(interrupted,1,message->{if(message.contains("正在校验"))throw new IllegalStateException("simulated interruption after copying");});
            throw new AssertionError("copy interruption expected");
        }catch(IllegalStateException expected){checks++;}
        check(Arrays.equals(before,bytes(interrupted)),"interrupted copy leaves source byte-identical");cleanTemps(interrupted);
        check(RadarArchivePatch.apply(interrupted,1,null).changed,"retry after copying interruption");
        check(Arrays.equals(data,Files.readAllBytes(fixture)),"input fixture never touched");
    }
    private static void preserveChanges()throws Exception{
        File dir=game("other-resource-change");byte[] before=bytes(dir);
        RadarArchivePatch.apply(dir,1,null);
        mutate(art(dir),before.length-2,121);
        RadarArchivePatch.apply(dir,2,null);RadarArchivePatch.apply(dir,0,null);
        before[before.length-2]=121;check(Arrays.equals(before,bytes(dir)),"unrelated later resource changes survive switch and restore");
        File tail=game("foreign-tail");before=bytes(tail);RadarArchivePatch.apply(tail,1,null);
        try(RandomAccessFile out=new RandomAccessFile(art(tail),"rw")){out.seek(out.length());out.write("FOREIGN_DATA".getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
        byte[] withForeign=bytes(tail);RadarArchivePatch.apply(tail,2,null);RadarArchivePatch.apply(tail,0,null);
        check(Arrays.equals(Arrays.copyOfRange(bytes(tail),withForeign.length-12,withForeign.length),Arrays.copyOfRange(withForeign,withForeign.length-12,withForeign.length)),"foreign appended data not truncated");
        check(Arrays.equals(hud(tail),original),"restore with foreign tail still restores HUD");
        File upper=game("uppercase");Files.move(art(upper).toPath(),upper.toPath().resolve("ART.RCF"));
        check(RadarArchivePatch.apply(upper,1,null).changed,"case-insensitive archive name");
        File alreadyLeft=game("initially-left");testHud(alreadyLeft,left);before=bytes(alreadyLeft);
        RadarArchivePatch.apply(alreadyLeft,2,null);RadarArchivePatch.apply(alreadyLeft,0,null);
        check(Arrays.equals(before,bytes(alreadyLeft)),"restore means original supplied layout, including an already-relocated HUD");
    }
    private static void realArchive(Path source)throws Exception{
        File dir=root.resolve("real").toFile();Files.createDirectories(dir.toPath());Files.copy(source,art(dir).toPath());
        String initial=RadarHudLayout.hash(Files.readAllBytes(art(dir).toPath()));
        RadarArchivePatch.apply(dir,1,null);check(Arrays.equals(hud(dir),left),"real RCF left member equals known profile");
        Files.copy(art(dir).toPath(),root.resolve("real-left.rcf"));
        RadarArchivePatch.apply(dir,2,null);check(Arrays.equals(hud(dir),right),"real RCF right member equals known profile");
        Files.copy(art(dir).toPath(),root.resolve("real-right.rcf"));
        RadarArchivePatch.apply(dir,0,null);
        check(initial.equals(RadarHudLayout.hash(Files.readAllBytes(art(dir).toPath()))),"real RCF restored exact SHA256");
        cleanTemps(dir);
    }
    public static void main(String[] args)throws Exception{
        fixture=Path.of(args[0]);original=Files.readAllBytes(Path.of(args[1]));left=Files.readAllBytes(Path.of(args[2]));right=Files.readAllBytes(Path.of(args[3]));
        root=Path.of(args[4]);Files.createDirectories(root);
        check(Arrays.equals(RadarHudLayout.build(original,1),left),"generated left prefix exact");
        check(Arrays.equals(RadarHudLayout.build(original,2),right),"generated right prefix exact");
        check(Arrays.equals(RadarHudLayout.build(left,2),right),"normalize previous left before right");
        check(Arrays.equals(RadarHudLayout.build(right,1),left),"normalize previous right before left");
        check(Arrays.equals(RadarHudLayout.original(right),original),"original code/data round trip");
        transactions();failures();preserveChanges();
        if(args.length>5)realArchive(Path.of(args[5]));
        System.out.println("PASS: "+checks+" real-filesystem radar archive transaction assertions; actual game rendering not executed");
    }
}
