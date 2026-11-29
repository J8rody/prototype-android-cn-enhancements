package android.graphics;
public class Bitmap {
    public enum Config {ALPHA_8,RGB_565,ARGB_4444,ARGB_8888,RGBA_F16,HARDWARE}
    public static Bitmap createBitmap(int width,int height,Config config){return new Bitmap(width,height);}
    private final int width,height;
    public Bitmap(int width,int height){this.width=width;this.height=height;}
    public int getWidth(){return width;}
    public int getHeight(){return height;}
}
