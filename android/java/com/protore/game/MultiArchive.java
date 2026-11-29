package com.protore.game;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Common bounded extraction policy for games, drivers and saves. */
final class MultiArchive {
    static final String FORMATS="ZIP / 7z / RAR";
    static final long GAME_LIMIT=64L<<30,DRIVER_LIMIT=768L<<20,SAVE_LIMIT=2L<<30;
    interface Progress {void update(String name,long bytes,int files);}
    interface Reader extends Closeable {Entry next()throws IOException;int read(byte[] buffer)throws IOException;}
    static final class Entry {
        final String name;final long size;final boolean directory,link,encrypted;
        Entry(String name,long size,boolean directory,boolean link,boolean encrypted){
            this.name=name;this.size=size;this.directory=directory;this.link=link;this.encrypted=encrypted;
        }
    }
    private MultiArchive(){}
    static boolean isPackage(String name){
        String n=name==null?"":name.toLowerCase(Locale.ROOT);
        return n.endsWith(".zip")||n.endsWith(".7z")||n.endsWith(".rar");
    }
    private static final class ZipReader implements Reader {
        final ZipInputStream zip;
        ZipReader(InputStream in){zip=new ZipInputStream(in);}
        public Entry next()throws IOException{
            ZipEntry entry=zip.getNextEntry();return entry==null?null:new Entry(entry.getName(),entry.getSize(),entry.isDirectory(),false,false);
        }
        public int read(byte[] bytes)throws IOException{return zip.read(bytes);}
        public void close()throws IOException{zip.close();}
    }
    static int extract(InputStream input,File root,long limit,int maxEntries,Progress progress)throws IOException{
        if(root.exists())throw new IOException("解压临时目录已存在，请重试");
        if(!root.mkdirs())throw new IOException("无法创建解压临时目录");
        File packed=null;boolean success=false;
        try(PushbackInputStream in=new PushbackInputStream(new BufferedInputStream(input),8)){
            byte[] magic=new byte[8];int count=0;
            while(count<magic.length){int n=in.read(magic,count,magic.length-count);if(n<0)break;count+=n;}
            in.unread(magic,0,count);
            Reader reader;
            boolean zip=count>=4&&magic[0]=='P'&&magic[1]=='K'&&((magic[2]==3&&magic[3]==4)||(magic[2]==5&&magic[3]==6));
            boolean seven=count>=6&&(magic[0]&255)==0x37&&(magic[1]&255)==0x7a&&(magic[2]&255)==0xbc&&(magic[3]&255)==0xaf&&magic[4]==0x27&&magic[5]==0x1c;
            boolean rar=count>=7&&magic[0]=='R'&&magic[1]=='a'&&magic[2]=='r'&&magic[3]=='!'&&magic[4]==0x1a&&magic[5]==7&&(magic[6]==0||magic[6]==1);
            if(zip)reader=new ZipReader(in);
            else if(seven||rar){
                packed=File.createTempFile(".protore-import-",".archive",root.getParentFile());
                byte[] buffer=new byte[1<<20];long bytes=0,nextCheck=0;long last=0;
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(packed))){
                    for(int n;(n=in.read(buffer))!=-1;){
                        bytes+=n;if(bytes>limit)throw new IOException("压缩包超过导入大小限制");
                        if(bytes>=nextCheck){space(root,16L<<20);nextCheck=bytes+(16L<<20);}
                        out.write(buffer,0,n);
                        long now=System.nanoTime();if(progress!=null&&now-last>=250000000){progress.update("正在读取压缩包",bytes,0);last=now;}
                    }
                }
                try{reader=new NativeArchive(packed);}
                catch(LinkageError e){throw new IOException("解压组件不可用，请重新安装本版 APK",e);}
            }else throw new IOException("无法识别压缩包，请选择单个 ZIP、7z 或 RAR 文件");
            int files;
            try(Reader r=reader){files=extractEntries(r,root,limit,maxEntries,progress);}
            success=true;return files;
        }finally{
            if(packed!=null)Files.deleteIfExists(packed.toPath());
            if(!success)delete(root);
        }
    }
    static int extractEntries(Reader reader,File root,long limit,int maxEntries,Progress progress)throws IOException{
        byte[] buffer=new byte[1<<16];long total=0,nextCheck=0,last=0;int entries=0,files=0;
        Set<String> names=new HashSet<>();String prefix=root.getCanonicalPath()+File.separator;
        for(Entry entry;(entry=reader.next())!=null;){
            if(++entries>maxEntries)throw new IOException("压缩包内文件数量过多");
            if(entry.link)throw new IOException("压缩包不能包含符号链接或硬链接");
            if(entry.encrypted)throw new IOException("暂不支持加密压缩包，请先解密后重新打包");
            String rootName=entry.name==null?"":entry.name.replace((char)92,'/');
            while(rootName.startsWith("./"))rootName=rootName.substring(2);
            if(entry.directory&&(rootName.isEmpty()||rootName.equals(".")))continue;
            String relative=LauncherArchive.safeRelativePath(entry.name);
            if(relative==null||relative.length()>4096||relative.indexOf(0)>=0||relative.split("/").length>64)throw new IOException("压缩包包含不安全或过长的文件路径");
            File destination=new File(root,relative).getCanonicalFile();
            if(!destination.getPath().startsWith(prefix))throw new IOException("压缩包文件路径越界");
            String key=relative.toLowerCase(Locale.ROOT);
            if(!names.add(key)&&(!entry.directory||!destination.isDirectory()))throw new IOException("压缩包包含重复文件："+relative);
            if(entry.directory){
                if(!destination.isDirectory()&&!destination.mkdirs())throw new IOException("无法创建解压目录");
                continue;
            }
            if(entry.size>limit-total)throw new IOException("压缩包解压后超过大小限制");
            if(entry.size>0)space(root,entry.size+(16L<<20));
            File parent=destination.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("无法创建解压目录");
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(destination))){
                long size=0;
                for(int n;(n=reader.read(buffer))!=-1;){
                    total+=n;size+=n;
                    if(total>limit||entry.size>=0&&size>entry.size)throw new IOException("解压数据大小异常或超过限制");
                    if(total>=nextCheck){space(root,16L<<20);nextCheck=total+(16L<<20);}
                    out.write(buffer,0,n);
                    long now=System.nanoTime();if(progress!=null&&now-last>=250000000){progress.update(relative,total,files);last=now;}
                }
                if(entry.size>=0&&size!=entry.size)throw new IOException("压缩包数据不完整："+relative);
            }
            files++;
        }
        if(files==0)throw new IOException("压缩包中没有可导入的文件");
        if(progress!=null)progress.update("解压完成",total,files);return files;
    }
    private static void space(File root,long required)throws IOException{
        long usable=root.getUsableSpace();if(usable>0&&usable<required)throw new IOException("存储空间不足，请腾出空间后重试");
    }
    static void delete(File file)throws IOException{
        if(file==null||!file.exists())return;
        if(file.isDirectory()&&!Files.isSymbolicLink(file.toPath())){
            File[] children=file.listFiles();if(children==null)throw new IOException("无法清理解压临时目录");
            for(File child:children)delete(child);
        }
        Files.deleteIfExists(file.toPath());
    }
}
