package com.protore.game;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Executor;

/** Shared background workflow for an immediate selection and a checked game launch. */
final class LauncherRadarTask {
    interface Listener {
        void started(File game,int mode,boolean launchAfter);
        void progress(File game,String message);
        void applied(File game,int mode,RadarArchivePatch.Result result,boolean launchAfter);
        void failed(File game,int mode,Exception error,boolean launchAfter);
    }
    interface Patcher {
        RadarArchivePatch.Result apply(File game,int mode,RadarArchivePatch.Progress progress)throws IOException;
    }
    private final Executor worker,ui;
    private final Listener listener;
    private final Patcher patcher;
    private volatile boolean busy;
    private int mode;
    LauncherRadarTask(Executor worker,Executor ui,Listener listener){
        this(worker,ui,listener,RadarArchivePatch::apply);
    }
    LauncherRadarTask(Executor worker,Executor ui,Listener listener,Patcher patcher){
        this.worker=worker;this.ui=ui;this.listener=listener;this.patcher=patcher;
    }
    boolean busy(){return busy;}
    int mode(){return mode;}
    synchronized boolean begin(File game,int position,boolean launchAfter){
        if(busy)return false;
        if(position!=RadarPositionConfig.sanitizeIndex(position))throw new IllegalArgumentException("无效的雷达位置");
        busy=true;mode=position;
        listener.started(game,position,launchAfter);
        try{
            worker.execute(()->run(game,position,launchAfter));
        }catch(RuntimeException error){
            busy=false;listener.failed(game,position,error,launchAfter);
        }
        return true;
    }
    private void run(File game,int position,boolean launchAfter){
        final RadarArchivePatch.Result result;
        try{
            result=patcher.apply(game,position,message->ui.execute(()->listener.progress(game,message)));
        }catch(Exception error){
            ui.execute(()->{busy=false;listener.failed(game,position,error,launchAfter);});
            return;
        }
        ui.execute(()->{busy=false;listener.applied(game,position,result,launchAfter);});
    }
}
