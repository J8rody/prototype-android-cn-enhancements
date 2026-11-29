package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;

/** Executes the production asynchronous workflow; optional fixture also uses the real RCF patcher. */
public final class LauncherRadarTaskTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static final class Queue implements Executor {
        final ArrayDeque<Runnable> pending=new ArrayDeque<>();
        public void execute(Runnable action){pending.add(action);}
        void drain(){while(!pending.isEmpty())pending.remove().run();}
    }
    static final class Host implements LauncherRadarTask.Listener {
        int starts,applied,failed,launched,stored,mode;boolean launchAfter,busyAtStart,busyAtFinish;
        LauncherRadarTask task;
        final List<String> events=new ArrayList<>();
        public void started(File game,int mode,boolean launchAfter){starts++;this.mode=mode;this.launchAfter=launchAfter;busyAtStart=task.busy();events.add("start");}
        public void progress(File game,String message){events.add(message);}
        public void applied(File game,int mode,RadarArchivePatch.Result result,boolean launchAfter){
            applied++;stored=mode;if(launchAfter)launched++;busyAtFinish=task.busy();events.add("applied");
        }
        public void failed(File game,int mode,Exception error,boolean launchAfter){failed++;busyAtFinish=task.busy();events.add("failed");}
    }
    static final class Patch implements LauncherRadarTask.Patcher {
        int calls,mode;File directory;boolean fail;
        public RadarArchivePatch.Result apply(File game,int mode,RadarArchivePatch.Progress progress)throws IOException{
            calls++;directory=game;this.mode=mode;progress.update("copy");progress.update("verify");
            if(fail)throw new IOException("injected update failure");
            return new RadarArchivePatch.Result(true,"done");
        }
    }
    static void queueFlow() {
        File game=new File("chosen-game");Queue worker=new Queue(),ui=new Queue();Host host=new Host();Patch patch=new Patch();
        LauncherRadarTask task=new LauncherRadarTask(worker,ui,host,patch);host.task=task;
        check(task.begin(game,2,false),"select starts task immediately");
        check(task.busy()&&task.mode()==2,"selection owns pending mode while working");
        check(host.starts==1&&host.busyAtStart&&!host.launchAfter,"selection disables controls synchronously");
        check(host.stored==0&&host.launched==0,"no premature saving or launch");
        check(worker.pending.size()==1&&patch.calls==0,"file work queued off UI thread");
        check(!task.begin(game,1,true),"launch rejected while selection in progress");
        worker.drain();
        check(patch.calls==1&&patch.mode==2&&patch.directory.equals(game),"selection reaches actual patch interface without clicking launch");
        check(task.busy()&&host.applied==0,"busy until UI receives completion");
        check(ui.pending.size()==3,"progress precedes completion on UI queue");
        ui.drain();
        check(host.events.equals(Arrays.asList("start","copy","verify","applied")),"progress/completion order preserved");
        check(host.applied==1&&host.stored==2&&host.launched==0,"select completes without launching game");
        check(!task.busy()&&!host.busyAtFinish,"controls can recover after success");
        check(task.begin(game,2,true),"start-game branch accepted after apply");
        worker.drain();check(host.launched==0,"start waits for verified completion");ui.drain();
        check(host.launched==1&&host.applied==2,"only launch branch enters game");
        patch.fail=true;
        check(task.begin(game,1,false),"failed selection can be attempted");
        worker.drain();ui.drain();
        check(host.failed==1&&host.stored==2&&host.applied==2,"failure preserves previous successful selection");
        check(host.launched==1&&!task.busy()&&!host.busyAtFinish,"failure re-enables controls and cannot launch");
        check(task.begin(game,1,true),"failed pre-launch check accepted");
        worker.drain();ui.drain();check(host.failed==2&&host.launched==1,"failed pre-launch check cannot start game");
        patch.fail=false;check(task.begin(game,0,false),"recovery retry accepted");worker.drain();ui.drain();
        check(host.stored==0&&host.applied==3&&host.failed==2,"restore commits after successful retry");
        int calls=patch.calls;
        try{task.begin(game,99,false);throw new AssertionError("invalid mode accepted");}catch(IllegalArgumentException expected){checks++;}
        check(!task.busy()&&patch.calls==calls,"invalid mode does not enqueue work");
        Host rejected=new Host();LauncherRadarTask stopped=new LauncherRadarTask(
                command->{throw new java.util.concurrent.RejectedExecutionException("worker unavailable");},ui,rejected,patch);rejected.task=stopped;
        check(stopped.begin(game,1,false),"worker rejection handled");
        check(rejected.failed==1&&!stopped.busy()&&rejected.applied==0,"worker failure restores idle state");
        check(RadarPositionConfig.appliedLabel(1).equals("已应用：左上角")&&RadarPositionConfig.appliedLabel(2).equals("已应用：右上角"),"applied status distinguishes sides");
        check(RadarPositionConfig.appliedLabel(0).equals("已应用：修改前的位置"),"restore status is concise");
    }
    static void realFiles(Path fixture,Path directory)throws Exception{
        Files.createDirectories(directory);File game=directory.toFile();Path art=directory.resolve("art.rcf");Files.copy(fixture,art);
        byte[] original=Files.readAllBytes(art);Queue worker=new Queue(),ui=new Queue();Host host=new Host();
        LauncherRadarTask task=new LauncherRadarTask(worker,ui,host);host.task=task;
        check(task.begin(game,1,false),"real immediate selection accepted");worker.drain();
        check(!Arrays.equals(original,Files.readAllBytes(art)),"real RCF changes before any start-game request");
        check(host.launched==0,"real selection never enters game");ui.drain();
        check(host.stored==1&&host.applied==1&&host.failed==0,"real successful selection delivered to UI");
        byte[] left=Files.readAllBytes(art);long modified=Files.getLastModifiedTime(art).toMillis();
        check(task.begin(game,1,true),"launch check accepted");worker.drain();ui.drain();
        check(Arrays.equals(left,Files.readAllBytes(art))&&Files.getLastModifiedTime(art).toMillis()==modified,"launch after apply does not rewrite RCF");
        check(host.launched==1,"verified launch completes once");
        check(task.begin(game,2,false),"real right selection accepted");worker.drain();ui.drain();
        check(!Arrays.equals(left,Files.readAllBytes(art))&&host.stored==2&&host.launched==1,"right applied while remaining in launcher");
        check(task.begin(game,0,false),"real restore accepted");worker.drain();ui.drain();
        check(Arrays.equals(original,Files.readAllBytes(art))&&host.stored==0&&host.launched==1,"restore completes in launcher with exact initial archive");
        try(var files=Files.list(directory)){check(files.noneMatch(p->p.getFileName().toString().endsWith(".tmp")),"workflow leaves no temporary archive");}
    }
    public static void main(String[] args)throws Exception{
        queueFlow();boolean real=args.length==2;if(real)realFiles(Path.of(args[0]),Path.of(args[1]));
        System.out.println("PASS: "+checks+" immediate radar workflow assertions; real-filesystem integration="+real+"; Android widgets not executed");
    }
}
