package android.graphics;
public class RadialGradient extends Shader {
    public final float x,y,radius;
    public final int[] colors;
    public final float[] stops;
    public RadialGradient(float x,float y,float radius,int[] colors,float[] stops,TileMode mode) {
        this.x=x;this.y=y;this.radius=radius;this.colors=colors.clone();this.stops=stops==null?null:stops.clone();
    }
}
