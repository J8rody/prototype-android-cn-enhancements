package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;

public final class GraphicsStartupRecoveryTest {
    static int checks;
    static final String STARTUP="vulkan: Turnip failed here before: startup crash\nvulkan: using the system driver (vulkan_driver = turnip forces Turnip)\nDllMain returned 1\nEngineInitialize\n";
    static final String DXVK="Adreno (TM) 830:\nDriver : Qualcomm Technologies Inc. Adreno Vulkan Driver 0.800.72\nDxvkMemoryAllocator: Memory allocation failed\nDxvkBuffer: Failed to create buffer, size 90808, usage 1, memory flags 6\n";
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static final class Env implements GraphicsStartupRecovery.Environment {
        final Map<String,String> values=new HashMap<>();boolean reject;int writes;
        public String get(String name){return values.get(name);}
        public void set(String name,String value)throws IOException{if(reject)throw new IOException("setenv denied");writes++;values.put(name,value);}
    }
    static final class State implements AutoCloseable {
        final Path root=Files.createTempDirectory("proto-graphics-startup"),base=root.resolve("files"),libs=root.resolve("native");
        final Env env=new Env();
        State()throws Exception{
            Files.createDirectories(base);Files.createDirectories(libs);
            Files.writeString(base.resolve("proto-native.log"),STARTUP);Files.writeString(base.resolve("app_process64_d3d9.log"),DXVK);
            Files.writeString(base.resolve("turnip_failed"),"same core build\nprevious startup crash\n");
            Files.write(libs.resolve("libvulkan_freedreno.so"),new byte[]{1});
        }
        GraphicsStartupRecovery.Decision decide()throws Exception{return GraphicsStartupRecovery.evaluate(base.toFile(),libs.toFile(),env);}
        GraphicsStartupRecovery.Decision prepare(){return GraphicsStartupRecovery.prepare(base.toFile(),libs.toFile(),env);}
        public void close()throws Exception{MultiArchive.delete(root.toFile());}
    }
    static void policies()throws Exception{
        try(State s=new State()){
            check(s.decide().retry,"reported fallback signature recognized");
            byte[] marker=Files.readAllBytes(s.base.resolve("turnip_failed"));
            GraphicsStartupRecovery.Decision result=s.prepare();
            check(result.retry&&"turnip".equals(s.env.get(GraphicsStartupRecovery.DRIVER))&&s.env.writes==1,"before-SDL override requests existing Turnip");
            check(Files.exists(s.base.resolve("turnip_failed")),"recovery does not directly delete native failure guard");
            check(java.util.Arrays.equals(marker,Files.readAllBytes(s.base.resolve("turnip_failed.before-recovery"))),"old marker backed up exactly");
            check(Files.readString(s.base.resolve("graphics-startup.log")).contains("retryTurnip=true"),"decision persisted for offline diagnosis");
            check(s.env.values.size()==1&&!Files.exists(s.base.resolve("protore.ini")),"no INI, LSFG or unrelated environment mutation");
            // The original native mode=turnip branch unlinks this marker before selecting a driver.
            Files.delete(s.base.resolve("turnip_failed"));
            Files.writeString(s.base.resolve("proto-native.log"),"vulkan: Turnip startup ok\nEngineInitialize returned 1\n");
            Env freshProcess=new Env();
            check(!GraphicsStartupRecovery.prepare(s.base.toFile(),s.libs.toFile(),freshProcess).retry,"next cold start after success needs no recovery");
            check(freshProcess.writes==0,"next cold start retains automatic mode");
        }
        for(String explicit:new String[]{"system","turnip","custom"}){
            try(State s=new State()){
                s.env.values.put(GraphicsStartupRecovery.DRIVER,explicit);
                check(!s.prepare().retry&&s.env.writes==0,"explicit environment respected: "+explicit);
            }
        }
        try(State s=new State()){
            String ini="vulkan_driver = system # deliberate selection\nlsfg_multiplier = 2\n";Files.writeString(s.base.resolve("protore.ini"),ini);
            check(!s.prepare().retry&&s.env.writes==0,"explicit system INI respected");
            check(Files.readString(s.base.resolve("protore.ini")).equals(ini),"INI byte content preserved");
            s.env.values.put(GraphicsStartupRecovery.DRIVER,"auto");check(s.decide().retry,"environment auto overrides file exactly like native Setting");
        }
        for(String replacement:new String[]{DXVK.replace("830","840"),DXVK.replace("Qualcomm Technologies","Other vendor"),
                DXVK.replace("memory flags 6","memory flags 1"),DXVK.replace("size 90808","size 0"),
                DXVK.replace("size 90808","size 1073741824"),DXVK.replace("Memory allocation failed","normal startup")}){
            try(State s=new State()){Files.writeString(s.base.resolve("app_process64_d3d9.log"),replacement);check(!s.prepare().retry&&s.env.writes==0,"unrelated signature cannot trigger retry");}
        }
        try(State s=new State()){
            Files.delete(s.base.resolve("turnip_failed"));check(!s.prepare().retry&&s.env.writes==0,"normal start without marker unchanged");
        }
        try(State s=new State()){
            Files.delete(s.libs.resolve("libvulkan_freedreno.so"));check(!s.decide().retry,"no Turnip means no forced route");
            Path custom=s.root.resolve("custom.so");Files.write(custom,new byte[]{1});s.env.values.put("PROTORE_CUSTOM_DRIVER",custom.toString());
            check(s.prepare().retry,"existing imported driver can be retried");
            check(s.env.get("PROTORE_CUSTOM_DRIVER").equals(custom.toString()),"imported driver selection preserved");
        }
        try(State s=new State()){
            Files.delete(s.base.resolve("proto-native.log"));check(!s.prepare().retry&&s.env.writes==0,"missing native log cannot trigger retry");
        }
        try(State s=new State()){
            Files.setLastModifiedTime(s.base.resolve("app_process64_d3d9.log"),FileTime.fromMillis(1));
            check(!s.prepare().retry&&s.env.writes==0,"logs from different runs cannot be paired");
        }
        try(State s=new State()){
            Files.writeString(s.base.resolve("proto-native.log"),"vulkan: using Mesa Turnip\nDllMain returned 1\n");
            check(!s.prepare().retry&&s.env.writes==0,"fresh real Turnip failure is not silently bypassed");
        }
        try(State s=new State()){
            s.env.reject=true;check(!s.prepare().retry,"failed setenv is reported as unapplied");
            check(Files.readString(s.base.resolve("graphics-startup.log")).contains("setenv denied"),"setenv failure diagnosable");
            check(Files.exists(s.base.resolve("turnip_failed")),"setenv failure leaves failure guard intact");
        }
    }
    static void actualLogPair(Path logs)throws Exception{
        try(State s=new State()){
            Files.copy(logs.resolve("proto-native.log"),s.base.resolve("proto-native.log"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(logs.resolve("app_process64_d3d9.log"),s.base.resolve("app_process64_d3d9.log"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            check(s.prepare().retry&&"turnip".equals(s.env.get(GraphicsStartupRecovery.DRIVER)),"actual submitted logs trigger guarded recovery");
            check(Files.exists(s.base.resolve("turnip_failed.before-recovery")),"actual-log recovery retains marker evidence");
        }
    }
    public static void main(String[] args)throws Exception{
        policies();if(args.length==1)actualLogPair(Path.of(args[0]));
        System.out.println("PASS: "+checks+" graphics startup recovery assertions; actual submitted logs="+(args.length==1)+"; GPU execution not tested");
    }
}
