package com.protore.game;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Retry a known unusable automatic fallback; explicit driver selections remain authoritative. */
final class GraphicsStartupRecovery {
    interface Environment {String get(String name);void set(String name,String value)throws Exception;}
    static final String DRIVER="PROTORE_VULKAN_DRIVER";
    static final class Decision {
        final boolean retry;final String reason;
        Decision(boolean retry,String reason){this.retry=retry;this.reason=reason;}
    }
    private GraphicsStartupRecovery(){}
    private static String tail(File file,int limit)throws IOException{
        if(!file.isFile())return "";
        try(RandomAccessFile input=new RandomAccessFile(file,"r")){
            long length=input.length();int size=(int)Math.min(length,limit);input.seek(length-size);
            byte[] bytes=new byte[size];input.readFully(bytes);return new String(bytes,StandardCharsets.UTF_8);
        }
    }
    private static String requestedMode(File base,String environment)throws IOException{
        if(environment!=null)return environment.trim().toLowerCase(Locale.ROOT);
        String mode="auto";
        for(String line:tail(new File(base,"protore.ini"),65536).split("\r?\n")){
            int comment=line.length();int hash=line.indexOf('#'),semicolon=line.indexOf(';');
            if(hash>=0)comment=Math.min(comment,hash);if(semicolon>=0)comment=Math.min(comment,semicolon);
            String body=line.substring(0,comment);int equals=body.indexOf('=');
            if(equals>=0&&body.substring(0,equals).trim().equalsIgnoreCase("vulkan_driver"))
                mode=body.substring(equals+1).trim().toLowerCase(Locale.ROOT);
        }return mode;
    }
    static Decision evaluate(File base,File nativeLibraries,Environment environment)throws IOException{
        if(base==null)return new Decision(false,"no application storage");
        String mode=requestedMode(base,environment.get(DRIVER));
        if(!mode.equals("auto"))return new Decision(false,"driver selection is explicit: "+mode);
        File marker=new File(base,"turnip_failed");
        if(!marker.isFile()||marker.length()==0)return new Decision(false,"no Turnip failure marker");
        boolean available=nativeLibraries!=null&&(new File(nativeLibraries,"libvulkan_freedreno.so").isFile()
                ||new File(nativeLibraries,"libvulkan_freedreno_next.so").isFile());
        String custom=environment.get("PROTORE_CUSTOM_DRIVER");
        available|=custom!=null&&new File(custom).isFile();
        if(!available)return new Decision(false,"no existing Turnip/custom driver to retry");
        File nativeLog=new File(base,"proto-native.log"),dxvkLog=new File(base,"app_process64_d3d9.log");
        if(!nativeLog.isFile()||!dxvkLog.isFile())return new Decision(false,"missing paired startup logs");
        if(Math.abs(nativeLog.lastModified()-dxvkLog.lastModified())>300000)
            return new Decision(false,"startup logs do not belong to the same time window");
        String startup=tail(nativeLog,262144).toLowerCase(Locale.ROOT),dxvk=tail(dxvkLog,524288).toLowerCase(Locale.ROOT);
        if(!startup.contains("turnip failed here before:")||!startup.contains("using the system driver")
                ||!startup.contains("dllmain returned 1"))
            return new Decision(false,"previous run was not the failed Turnip-to-system fallback");
        if(!Pattern.compile("adreno\\s*(?:\\(tm\\))?\\s*830\\b").matcher(dxvk).find()
                ||!dxvk.contains("qualcomm technologies")||!dxvk.contains("memory allocation failed"))
            return new Decision(false,"not the reported Adreno 830 system-driver allocation failure");
        Matcher failure=Pattern.compile("failed to create buffer, size (\\d+), usage \\d+, memory flags 6\\b").matcher(dxvk);
        if(!failure.find())return new Decision(false,"no host-visible coherent buffer allocation failure");
        long size;
        try{size=Long.parseLong(failure.group(1));}catch(NumberFormatException error){return new Decision(false,"invalid failed buffer size");}
        if(size<=0||size>(1<<20))return new Decision(false,"allocation failure is outside the targeted small-buffer case");
        return new Decision(true,"Adreno 830: old Turnip marker forced the system driver; host-visible buffer "+size+" failed");
    }
    static Decision prepare(File base,File nativeLibraries,Environment environment){
        Decision decision;
        try{
            decision=evaluate(base,nativeLibraries,environment);
            if(decision.retry){
                environment.set(DRIVER,"turnip");
                if(!"turnip".equals(environment.get(DRIVER)))throw new IOException("driver override was not applied");
                try{
                    Files.copy(new File(base,"turnip_failed").toPath(),new File(base,"turnip_failed.before-recovery").toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                }catch(IOException ignored){/* Native turnip mode removes the marker; backup failure must not block startup. */}
            }
        }catch(Exception error){decision=new Decision(false,"recovery check failed: "+error.getClass().getSimpleName()+": "+error.getMessage());}
        record(base,decision);return decision;
    }
    private static void record(File base,Decision decision){
        if(base==null)return;
        File log=new File(base,"graphics-startup.log");
        try{
            if(log.length()>131072)Files.move(log.toPath(),new File(base,"graphics-startup.prev.log").toPath(),StandardCopyOption.REPLACE_EXISTING);
            try(FileOutputStream out=new FileOutputStream(log,true)){
                String line=System.currentTimeMillis()+" retryTurnip="+decision.retry+" "+decision.reason+"\n";
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        }catch(IOException ignored){/* Diagnostics do not control game startup. */}
    }
}
