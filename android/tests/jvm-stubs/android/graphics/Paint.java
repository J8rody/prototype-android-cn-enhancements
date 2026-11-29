package android.graphics;
public class Paint {
    public enum Style {FILL,STROKE,FILL_AND_STROKE}
    public enum Align {LEFT,CENTER,RIGHT}
    private float size;
    private int color;
    private float strokeWidth=1;
    private Style style=Style.FILL;
    private Align align=Align.LEFT;
    private Shader shader;
    private MaskFilter maskFilter;
    public Paint(int flags) {}
    public Typeface setTypeface(Typeface face) {return face;}
    public void setTextAlign(Align align) {this.align=align;}
    public Align getTextAlign() {return align;}
    public void setLetterSpacing(float spacing) {}
    public void setStyle(Style style) {this.style=style;}
    public Style getStyle() {return style;}
    public MaskFilter setMaskFilter(MaskFilter filter) {MaskFilter old=maskFilter;maskFilter=filter;return old;}
    public MaskFilter getMaskFilter() {return maskFilter;}
    public Shader setShader(Shader value) {Shader old=shader;shader=value;return old;}
    public Shader getShader() {return shader;}
    public void setAlpha(int a) {color=(color&0xffffff)|(a<<24);}
    public void setColor(int c) {color=c;}
    public int getColor() {return color;}
    public void setStrokeWidth(float width) {strokeWidth=width;}
    public float getStrokeWidth() {return strokeWidth;}
    public void setTextSize(float size) {this.size=size;}
    public float getTextSize() {return size;}
    // Conservative CJK width, unlike the old half-em-for-all approximation.
    // Host tests still do not claim Android font rasterization equivalence.
    public float measureText(String text) {
        float width=0;
        for(int i=0;i<text.length();){int cp=text.codePointAt(i);i+=Character.charCount(cp);width+=size*(cp>=0x2e80?1f:.55f);}
        return width;
    }
}
