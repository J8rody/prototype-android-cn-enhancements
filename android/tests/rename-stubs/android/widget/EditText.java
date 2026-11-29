package android.widget;

import android.content.Context;
import android.text.Editable;
import android.view.View;
import java.lang.reflect.Proxy;

/** Minimal text-entry double for executing the production rename action. */
public final class EditText extends View {
    private String value="";
    public EditText(Context context){super(context);}
    public void setSingleLine(boolean single){}
    public void setHint(CharSequence hint){}
    public void setText(CharSequence text){value=text.toString();}
    public void setSelectAllOnFocus(boolean select){}
    public boolean requestFocus(){return true;}
    public Editable getText(){
        return (Editable)Proxy.newProxyInstance(Editable.class.getClassLoader(),new Class<?>[]{Editable.class},
                (proxy,method,args)->method.getName().equals("toString")?value:null);
    }
}
