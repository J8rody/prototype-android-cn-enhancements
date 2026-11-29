package android.view;
import android.content.Context;
public class View {
    public int hapticFeedbackCalls;
    public int animationInvalidations;
    private final Context context;
    public View(Context context) { this.context = context; }
    public Context getContext() { return context; }
    public int getWidth() { return 1600; }
    public int getHeight() { return 900; }
    public WindowInsets getRootWindowInsets() { return null; }
    public void invalidate() {}
    public void postInvalidateOnAnimation() {animationInvalidations++;}
    public void setHapticFeedbackEnabled(boolean enabled) {}
    public boolean performHapticFeedback(int effect) { hapticFeedbackCalls++; return true; }
    public boolean postDelayed(Runnable work, long delay) { return true; }
    public boolean removeCallbacks(Runnable work) { return true; }
    public void onWindowFocusChanged(boolean focused) {}
    protected void onAttachedToWindow() {}
    protected void onDetachedFromWindow() {}
}
