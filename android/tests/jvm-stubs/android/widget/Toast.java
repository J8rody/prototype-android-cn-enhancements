package android.widget;
import android.content.Context;
import java.util.ArrayList;
import java.util.List;
public final class Toast {
    public static final int LENGTH_SHORT=0,LENGTH_LONG=1;
    public static final List<String> messages=new ArrayList<>();
    private final String text;
    private Toast(String text){this.text=text;}
    public static Toast makeText(Context context,CharSequence text,int duration){return new Toast(text.toString());}
    public void show(){messages.add(text);}
}
