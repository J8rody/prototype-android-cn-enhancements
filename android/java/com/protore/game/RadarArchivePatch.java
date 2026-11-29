package com.protore.game;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Pre-launch resource update. The active RCF is read-only until a verified sibling is atomically installed. */
final class RadarArchivePatch {
    private static final String MEMBER="art/hud/protohud.gfx", BACKUP_MAGIC="PROTORE_RADAR_BACKUP_1";
    private static final int MAX_HUD=2<<20, BUFFER=1<<20;
    interface Progress {void update(String message);}
    interface AtomicMover {void move(File source,File target)throws IOException;}
    private static final AtomicMover MOVE=(source,target)->Files.move(source.toPath(),target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    static final class Result {
        final boolean changed;
        final String message;
        Result(boolean changed,String message){this.changed=changed;this.message=message;}
    }
    private RadarArchivePatch(){}
    private static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static void note(Progress progress,String text){if(progress!=null)progress.update(text);}
    private static IOException invalid(String text){return new IOException(text+"；art.rcf 未替换");}
    private static boolean overlaps(long a,long n,long b,long m){return a<b+m&&b<a+n;}
    private static boolean range(long at,long length,long total){return at>=60&&length>0&&at<=total&&length<=total-at;}
    private static byte[] read(RandomAccessFile file,long at,int count)throws IOException{
        byte[] bytes=new byte[count];file.seek(at);file.readFully(bytes);return bytes;
    }
    private static long u32(byte[] bytes,int at){return RadarHudLayout.u32(bytes,at);}
    private static void put(RandomAccessFile file,long at,long value)throws IOException{
        if(value<0||value>0xffffffffL)throw invalid("归档超过 RCF 地址范围");
        byte[] bytes=new byte[4];RadarHudLayout.put(bytes,0,value,4);file.seek(at);file.write(bytes);
    }
    private static String hex(byte[] bytes){StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    private static long nameHash(String name){
        long value=0;for(byte raw:name.replace('/',(char)92).getBytes(StandardCharsets.US_ASCII)){
            int c=raw&255;value=(value*31+c+(c<97?32:0))&0xffffffffL;
        }return value;
    }
    private static final class Archive {
        final long length,record,offset,otherEnd;final int size;final byte[] topology;
        Archive(long length,long record,long offset,int size,long otherEnd,byte[] topology){
            this.length=length;this.record=record;this.offset=offset;this.size=size;this.otherEnd=otherEnd;this.topology=topology;
        }
        static Archive open(RandomAccessFile file)throws IOException{
            long total=file.length();if(total<60||total>0xffffffffL)throw invalid("RCF 文件大小不受支持");
            byte[] header=read(file,0,60);
            byte[] magic="ATG CORE CEMENT LIBRARY".getBytes(StandardCharsets.US_ASCII);
            for(int i=0;i<magic.length;i++)if(header[i]!=magic[i])throw invalid("不是有效的 RCF 归档");
            if(header[magic.length]!=0||header[32]!=2||header[33]!=1||header[34]!=0||header[35]!=1)throw invalid("RCF 版本不受支持");
            long table=u32(header,36),tableSize=u32(header,40),namesAt=u32(header,44),namesSize=u32(header,48),count=u32(header,56);
            if(count<1||count>200000||tableSize!=count*12||!range(table,tableSize,total)||namesSize<8||namesSize>64L*1024*1024
                    ||!range(namesAt,namesSize,total)||overlaps(table,tableSize,namesAt,namesSize))throw invalid("RCF 目录范围无效");
            byte[] toc=read(file,table,(int)tableSize),names=read(file,namesAt,(int)namesSize);
            Set<Long> keys=new HashSet<>(),named=new HashSet<>();int target=-1;
            for(int i=0;i<count;i++){
                int p=i*12;long key=u32(toc,p),at=u32(toc,p+4),size=u32(toc,p+8);
                if(!keys.add(key)||!range(at,size,total)||overlaps(at,size,table,tableSize)||overlaps(at,size,namesAt,namesSize))
                    throw invalid("RCF 成员范围无效或 hash 重复");
            }
            int p=8;
            for(int i=0;i<count;i++){
                if(p>names.length-16)throw invalid("RCF 名字目录截断");
                long length=u32(names,p+12);
                if(length<1||length>1024||p+19L+length>names.length||names[p+15+(int)length]!=0)throw invalid("RCF 成员名字无效");
                for(int j=0;j<length-1;j++)if(names[p+16+j]<=0||names[p+16+j]>=127)throw invalid("RCF 成员名字编码不受支持");
                String name=new String(names,p+16,(int)length-1,StandardCharsets.US_ASCII).replace((char)92,'/');
                if(name.startsWith("/"))name=name.substring(1);
                long key=nameHash(name);if(!keys.contains(key)||!named.add(key))throw invalid("RCF 名字与目录不匹配");
                if(MEMBER.equalsIgnoreCase(name)){
                    for(int j=0;j<count;j++)if(u32(toc,j*12)==key){if(target!=-1)throw invalid("存在多个 HUD 成员");target=j;}
                }
                p+=19+(int)length;
            }
            if(p!=names.length||target<0)throw invalid("未找到唯一的 "+MEMBER);
            long at=u32(toc,target*12+4),size=u32(toc,target*12+8),otherEnd=Math.max(table+tableSize,namesAt+namesSize);
            if(size<16||size>MAX_HUD)throw invalid("HUD 成员大小异常");
            for(int i=0;i<count;i++)if(i!=target){
                long a=u32(toc,i*12+4),n=u32(toc,i*12+8);
                if(overlaps(at,size,a,n))throw invalid("HUD 与其他成员范围重叠");
                otherEnd=Math.max(otherEnd,a+n);
            }
            Arrays.fill(toc,target*12+4,target*12+12,(byte)0);
            MessageDigest hash=digest();hash.update(header);hash.update(toc);hash.update(names);
            return new Archive(total,table+target*12,at,(int)size,otherEnd,hash.digest());
        }
    }
    private static final class Backup {
        final long length,record,offset;final byte[] topology,hud;
        Backup(Archive archive,byte[] hud){length=archive.length;record=archive.record;offset=archive.offset;topology=archive.topology;this.hud=hud;}
        Backup(long length,long record,long offset,byte[] topology,byte[] hud){this.length=length;this.record=record;this.offset=offset;this.topology=topology;this.hud=hud;}
        byte[] bytes()throws IOException{
            ByteArrayOutputStream buffer=new ByteArrayOutputStream();
            try(DataOutputStream out=new DataOutputStream(buffer)){
                out.writeUTF(BACKUP_MAGIC);out.writeLong(length);out.writeLong(record);out.writeLong(offset);
                out.writeInt(hud.length);out.write(topology);out.write(hud);
            }
            byte[] body=buffer.toByteArray();buffer.write(digest().digest(body));return buffer.toByteArray();
        }
        static Backup load(File path)throws IOException{
            if(Files.isSymbolicLink(path.toPath())||path.length()<128||path.length()>MAX_HUD+256)throw invalid("雷达备份文件无效");
            byte[] data=Files.readAllBytes(path.toPath());int end=data.length-32;
            if(!Arrays.equals(digest().digest(Arrays.copyOf(data,end)),Arrays.copyOfRange(data,end,data.length)))throw invalid("雷达备份校验失败");
            try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data,0,end))){
                if(!BACKUP_MAGIC.equals(in.readUTF()))throw invalid("雷达备份格式不受支持");
                long length=in.readLong(),record=in.readLong(),offset=in.readLong();int size=in.readInt();
                if(length<60||length>0xffffffffL||record<60||record+12>length||size<16||size>MAX_HUD||!range(offset,size,length))
                    throw invalid("雷达备份范围无效");
                byte[] topology=new byte[32],hud=new byte[size];in.readFully(topology);in.readFully(hud);
                if(in.available()!=0)throw invalid("雷达备份长度不匹配");
                RadarHudLayout.original(hud);return new Backup(length,record,offset,topology,hud);
            }
        }
        void validate(Archive archive)throws IOException{
            if(record!=archive.record||!Arrays.equals(topology,archive.topology))throw invalid("雷达备份与当前归档目录不匹配");
        }
    }
    private static void saveBackup(File target,Backup backup)throws IOException{
        if(target.exists())throw invalid("已有雷达备份，拒绝覆盖");
        File stage=File.createTempFile(".protore-radar-backup-",".tmp",target.getParentFile());
        try{
            try(FileOutputStream out=new FileOutputStream(stage)){out.write(backup.bytes());out.getFD().sync();}
            Backup.load(stage);MOVE.move(stage,target);
        }finally{Files.deleteIfExists(stage.toPath());}
    }
    private static boolean ownedTail(RandomAccessFile source,Archive archive,Backup backup)throws IOException{
        if(archive.length<backup.length||archive.otherEnd>backup.length)return false;
        if(!Arrays.equals(read(source,backup.offset,backup.hud.length),backup.hud))return false;
        long p=backup.length;
        while(p<archive.length){
            long aligned=(p+2047)&~2047L;if(aligned>=archive.length)return false;
            for(byte b:read(source,p,(int)(aligned-p)))if(b!=0)return false;
            byte[] header=read(source,aligned,8);long size=u32(header,4);
            if(size<16||size>MAX_HUD||size>archive.length-aligned)return false;
            if(!RadarHudLayout.isManaged(read(source,aligned,(int)size)))return false;
            p=aligned+size;
        }return p==archive.length;
    }
    private static byte[] copy(RandomAccessFile source,RandomAccessFile destination,long keep)throws IOException{
        MessageDigest hash=digest();byte[] buffer=new byte[BUFFER];source.seek(0);destination.seek(0);long p=0;
        for(int n;(n=source.read(buffer))!=-1;){
            hash.update(buffer,0,n);if(p<keep)destination.write(buffer,0,(int)Math.min(n,keep-p));p+=n;
        }
        if(p!=source.length()||p<keep)throw invalid("复制时原归档发生变化");
        destination.setLength(keep);return hash.digest();
    }
    private static byte[] hashFile(File file)throws IOException{
        MessageDigest hash=digest();byte[] buffer=new byte[BUFFER];
        try(FileInputStream in=new FileInputStream(file)){for(int n;(n=in.read(buffer))!=-1;)hash.update(buffer,0,n);}return hash.digest();
    }
    private static byte[] hashPrefix(RandomAccessFile file,long keep,long record)throws IOException{
        MessageDigest hash=digest();byte[] buffer=new byte[BUFFER];file.seek(0);long p=0;
        while(p<keep){
            int n=file.read(buffer,0,(int)Math.min(buffer.length,keep-p));if(n<0)throw invalid("归档副本意外截断");
            for(long i=Math.max(p,record+4);i<Math.min(p+n,record+12);i++)buffer[(int)(i-p)]=0;
            hash.update(buffer,0,n);p+=n;
        }return hash.digest();
    }
    static synchronized Result apply(File directory,int mode,Progress progress)throws IOException{
        return apply(directory,mode,progress,MOVE);
    }
    static synchronized Result apply(File directory,int mode,Progress progress,AtomicMover mover)throws IOException{
        if(mode<0||mode>2)throw invalid("无效的雷达位置");
        File parent=directory.getCanonicalFile();File archiveFile=null;File[] children=parent.listFiles();
        if(children!=null)for(File child:children)if(child.getName().equalsIgnoreCase("art.rcf")){
            if(archiveFile!=null)throw invalid("游戏目录中存在多个 art.rcf");archiveFile=child;
        }
        if(archiveFile==null||!archiveFile.isFile()||Files.isSymbolicLink(archiveFile.toPath()))throw invalid("未找到可用的 art.rcf");
        if(mode==0){
            boolean anyBackup=false;if(children!=null)for(File f:children)anyBackup|=f.getName().startsWith(".protore-radar-")&&f.getName().endsWith(".backup");
            if(!anyBackup)return new Result(false,"保留当前游戏文件的雷达位置");
        }
        File lockFile=new File(parent,".protore-radar.lock");
        if(Files.isSymbolicLink(lockFile.toPath()))throw invalid("雷达锁文件不能是链接");
        try(RandomAccessFile lock=new RandomAccessFile(lockFile,"rw")){
            try(FileLock held=lock.getChannel().tryLock()){
                if(held==null)throw invalid("另一个雷达更新任务正在运行");
                File[] leftovers=parent.listFiles((dir,name)->name.endsWith(".tmp")&&
                        (name.startsWith(".protore-radar-art-")||name.startsWith(".protore-radar-backup-")));
                if(leftovers!=null)for(File stale:leftovers)Files.deleteIfExists(stale.toPath());
                return update(archiveFile,mode,progress,mover);
            }catch(OverlappingFileLockException e){throw invalid("另一个雷达更新任务正在运行");}
        }
    }
    private static Result update(File file,int mode,Progress progress,AtomicMover mover)throws IOException{
        note(progress,"正在检查雷达布局…");
        File stage=null;
        try{
            byte[] sourceHash,backupHash;File backupFile;
            try(RandomAccessFile source=new RandomAccessFile(file,"r")){
            Archive archive=Archive.open(source);byte[] current=read(source,archive.offset,archive.size);
            backupFile=new File(file.getParentFile(),".protore-radar-"+hex(archive.topology).substring(0,24)+".backup");
            if(mode==0&&!backupFile.exists())return new Result(false,"保留当前游戏文件的雷达位置");
            Backup backup=backupFile.exists()?Backup.load(backupFile):new Backup(archive,current);
            backup.validate(archive);
            byte[] desired=mode==0?backup.hud:RadarHudLayout.build(current,mode);
            if(mode==0)RadarHudLayout.original(current);
            if(Arrays.equals(current,desired))return new Result(false,mode==0?"雷达已是修改前的位置":"雷达已是"+RadarPositionConfig.choice(mode));
            long keep=ownedTail(source,archive,backup)?backup.length:archive.length;
            long usable=file.getParentFile().getUsableSpace();
            if(usable>0&&usable<keep+desired.length+(1<<20))throw invalid("剩余空间不足，需要约 "+((keep+(1<<20)-1)/(1<<20))+" MB 临时空间");
            if(!backupFile.exists()){note(progress,"正在备份原雷达 HUD…");saveBackup(backupFile,backup);}
            backupHash=hashFile(backupFile);
            stage=File.createTempFile(".protore-radar-art-",".tmp",file.getParentFile());
            try(RandomAccessFile output=new RandomAccessFile(stage,"rw")){
                note(progress,"正在准备 art.rcf 副本，请稍候…");sourceHash=copy(source,output,keep);
                boolean reuse=mode==0&&backup.offset+desired.length<=keep&&Arrays.equals(read(source,backup.offset,desired.length),desired);
                long at=backup.offset;
                if(!reuse){
                    at=(keep+2047)&~2047L;
                    if(at+desired.length>0xffffffffL)throw invalid("修改后归档超过 RCF 地址范围");
                    output.seek(keep);for(long p=keep;p<at;p++)output.write(0);output.write(desired);
                }
                put(output,archive.record+4,at);put(output,archive.record+8,desired.length);output.getFD().sync();
                note(progress,"正在校验雷达与其他游戏数据…");
                Archive checked=Archive.open(output);
                if(!Arrays.equals(checked.topology,archive.topology)||checked.offset!=at||checked.size!=desired.length
                        ||!Arrays.equals(read(output,at,desired.length),desired)
                        ||!Arrays.equals(hashPrefix(source,keep,archive.record),hashPrefix(output,keep,archive.record)))
                    throw invalid("归档副本校验失败");
            }
            }
            note(progress,"正在保存雷达布局…");
            if(!Arrays.equals(sourceHash,hashFile(file))||!Arrays.equals(backupHash,hashFile(backupFile)))throw invalid("处理期间原文件或备份被其他程序修改");
            // Only commit can replace art.rcf. Unsupported atomic moves fail with the source intact.
            mover.move(stage,file);
            return new Result(true,mode==0?"已恢复修改前的雷达位置":"已应用"+RadarPositionConfig.choice(mode)+"雷达与状态 HUD");
        }finally{if(stage!=null)Files.deleteIfExists(stage.toPath());}
    }
}
