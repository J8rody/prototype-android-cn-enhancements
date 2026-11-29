package android.graphics;
import java.util.ArrayList;
import java.util.List;
public class Canvas {
    public int lines,circles,bitmaps;
    public final List<List<float[]>> pathArcs=new ArrayList<>();
    public final List<Integer> pathColors=new ArrayList<>();
    public final List<MaskFilter> pathFilters=new ArrayList<>();
    public final List<Paint.Style> pathStyles=new ArrayList<>();
    public final List<Shader> pathShaders=new ArrayList<>();
    public final List<Path.FillType> pathFillTypes=new ArrayList<>();
    public int clippedPaths;
    public final List<Integer> bitmapAlphas=new ArrayList<>();
    public final List<Shader> circleShaders=new ArrayList<>();
    public final List<Float> circleRadii=new ArrayList<>();
    public final List<String> texts=new ArrayList<>();
    public final List<Integer> textColors=new ArrayList<>();
    public final List<float[]> textPositions=new ArrayList<>();
    public final List<Integer> layerAlphas=new ArrayList<>();
    public final List<float[]> roundRects=new ArrayList<>();
    public int restoredLayers;
    public Canvas() {}
    public Canvas(Bitmap bitmap) {}
    public void drawColor(int color) {}
    public void drawLine(float a,float b,float c,float d,Paint paint){lines++;}
    public void drawCircle(float x,float y,float radius,Paint paint){circles++;circleRadii.add(radius);circleShaders.add(paint.getShader());}
    public void drawRect(RectF rect,Paint paint) {}
    public void drawRoundRect(RectF rect,float rx,float ry,Paint paint) {
        roundRects.add(new float[]{rect.left,rect.top,rect.right,rect.bottom,rx,ry});
    }
    public int save() {return 1;}
    public boolean clipRect(RectF rect) {return true;}
    public boolean clipPath(Path path) {clippedPaths++;return true;}
    public void drawPath(Path path,Paint paint) {
        pathArcs.add(new ArrayList<>(path.arcs));pathColors.add(paint.getColor());pathFilters.add(paint.getMaskFilter());
        pathStyles.add(paint.getStyle());pathShaders.add(paint.getShader());pathFillTypes.add(path.fillType);
    }
    public void drawText(String text,float x,float y,Paint paint){texts.add(text);textColors.add(paint.getColor());textPositions.add(new float[]{x,y,paint.getTextSize()});}
    public void drawBitmap(Bitmap bitmap,float x,float y,Paint paint){bitmaps++;}
    public void drawBitmap(Bitmap bitmap,Rect source,RectF destination,Paint paint){bitmaps++;bitmapAlphas.add(paint.getColor()>>>24);}
    public int saveLayerAlpha(float left,float top,float right,float bottom,int alpha){layerAlphas.add(alpha);return layerAlphas.size();}
    public void restoreToCount(int count){restoredLayers++;}
}
