package android.graphics;
public class Path {
    public enum FillType {WINDING,EVEN_ODD,INVERSE_WINDING,INVERSE_EVEN_ODD}
    public enum Direction {CW,CCW}
    public FillType fillType=FillType.WINDING;
    public final java.util.List<float[]> arcs=new java.util.ArrayList<>();
    public boolean closed;
    public void reset() {arcs.clear();closed=false;}
    public void moveTo(float x,float y) {}
    public void lineTo(float x,float y) {}
    public void setFillType(FillType type) {fillType=type;}
    public void addCircle(float x,float y,float radius,Direction direction) {
        arcs.add(new float[]{x-radius,y-radius,x+radius,y+radius,0,direction==Direction.CW?360:-360,1});
    }
    public void arcTo(RectF oval,float start,float sweep,boolean move) {
        arcs.add(new float[]{oval.left,oval.top,oval.right,oval.bottom,start,sweep,move?1:0});
    }
    public void close() {closed=true;}
}
