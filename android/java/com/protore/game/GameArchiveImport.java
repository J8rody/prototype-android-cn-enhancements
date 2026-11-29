package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class GameArchiveImport {
    static final String CHECKING="正在检查游戏文件";
    static final String ARRANGING="正在整理游戏目录";
    static final String[] REQUIRED={"prototypeenginef.dll","proto_uv.dat","cementfiles.p3d","skuinfo.p3d",
            "art.rcf","cells.rcf","scripts.rcf","shaders.rcf","00woi.rcf"};
    private GameArchiveImport(){}
    static List<String> missing(File directory){
        java.util.Set<String> names=new java.util.HashSet<>();
        File[] files=directory==null?null:directory.listFiles();
        if(files!=null)for(File f:files)if(f.isFile()&&f.length()>0)names.add(f.getName().toLowerCase(Locale.ROOT));
        List<String> missing=new ArrayList<>();for(String name:REQUIRED)if(!names.contains(name))missing.add(name);return missing;
    }
    private static void find(File directory,List<File> matches,int depth)throws IOException{
        if(depth>64)throw new IOException("游戏压缩包目录层级过多");
        if(missing(directory).isEmpty()){matches.add(directory);return;}
        File[] children=directory.listFiles();if(children==null)return;
        for(File child:children)if(child.isDirectory()&&!Files.isSymbolicLink(child.toPath())){
            find(child,matches,depth+1);if(matches.size()>1)return;
        }
    }
    enum TargetState { AVAILABLE, COMPLETE, OCCUPIED }

    static File destination(File parent){return new File(parent,"Prototype");}

    static File selectedParent(File selected)throws IOException{
        File parent=selected.getAbsoluteFile();
        // Accept selecting Prototype itself without introducing Prototype/Prototype.
        if(parent.getName().equalsIgnoreCase("Prototype"))parent=parent.getParentFile();
        if(parent==null||!parent.isDirectory())throw new IOException("请选择有效的本地父文件夹");
        return parent.getCanonicalFile();
    }

    static TargetState inspect(File target){
        if(!Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS))return TargetState.AVAILABLE;
        if(Files.isSymbolicLink(target.toPath())||!target.isDirectory())return TargetState.OCCUPIED;
        return missing(target).isEmpty()?TargetState.COMPLETE:TargetState.OCCUPIED;
    }

    static File importPackage(InputStream input,File parent,MultiArchive.Progress progress)throws IOException{
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("无法创建游戏导入位置");
        File installed=destination(parent);
        if(inspect(installed)!=TargetState.AVAILABLE)throw new IOException("目标 Prototype 已存在，请使用已有游戏或更换导入位置");
        // Only clean this invocation's workspace, never similarly named user folders.
        File workspace=Files.createTempDirectory(parent.toPath(),".protore-game-import-").toFile();
        try{return install(input,new File(workspace,"content"),installed,progress);}
        finally{MultiArchive.delete(workspace);}
    }

    private static File install(InputStream input,File stage,File installed,MultiArchive.Progress progress)throws IOException{
        boolean claimed=false,committed=false;
        List<File> moved=new ArrayList<>();
        long[] extractedBytes={0};int[] extractedFiles={0};
        MultiArchive.Progress report=(entry,bytes,files)->{
            extractedBytes[0]=bytes;extractedFiles[0]=files;
            if(progress!=null)progress.update(entry,bytes,files);
        };
        try{
            MultiArchive.extract(input,stage,MultiArchive.GAME_LIMIT,200000,report);
            report.update(CHECKING,extractedBytes[0],extractedFiles[0]);
            List<File> found=new ArrayList<>();find(stage,found,0);
            if(found.isEmpty())throw new IOException("未找到完整的 Prototype 游戏目录，请确认包含核心 RCF、P3D、DLL 和 proto_uv.dat");
            if(found.size()!=1)throw new IOException("压缩包内有多个完整游戏目录，请只打包一份游戏后重试");
            File[] contents=found.get(0).listFiles();
            if(contents==null)throw new IOException("无法读取解压后的游戏文件");
            report.update(ARRANGING,extractedBytes[0],extractedFiles[0]);
            // Atomic exclusive reservation: even a late-arriving empty folder is not replaced.
            Files.createDirectory(installed.toPath());claimed=true;
            // Publish the engine last so an interrupted move cannot look like a ready game.
            java.util.Arrays.sort(contents,(a,b)->Boolean.compare(
                    a.getName().equalsIgnoreCase(REQUIRED[0]),b.getName().equalsIgnoreCase(REQUIRED[0])));
            for(File source:contents){
                File target=new File(installed,source.getName());
                Files.move(source.toPath(),target.toPath());moved.add(target);
            }
            committed=true;return installed;
        }finally{
            if(claimed&&!committed){
                for(File target:moved)MultiArchive.delete(target);
                // Do not recursively delete a directory another actor has written into.
                if(!installed.delete()&&installed.exists())throw new IOException("导入未完成，目标中仍有文件；请检查后更换位置重试");
            }
        }
    }
}
