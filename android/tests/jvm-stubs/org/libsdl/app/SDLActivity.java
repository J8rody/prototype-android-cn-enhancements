package org.libsdl.app;
import java.util.ArrayList;
import java.util.List;
public class SDLActivity {
    public static final List<String> keys=new ArrayList<>();
    public static final List<float[]> mouse=new ArrayList<>();
    public static void onNativeKeyDown(int key){keys.add("down:"+key);}
    public static void onNativeKeyUp(int key){keys.add("up:"+key);}
    public static void onNativeMouse(int state,int action,float x,float y,boolean relative){
        mouse.add(new float[]{state,action,x,y,relative?1:0});
    }
    public static void reset(){keys.clear();mouse.clear();}
}
