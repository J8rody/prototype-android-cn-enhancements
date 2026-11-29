package android.app;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.view.Window;

/** Recording surface only; production uses Android's native dialog. */
public final class AlertDialog implements DialogInterface {
    public static AlertDialog last;
    public String title, message;
    public View content;
    public boolean showing;
    public DialogInterface.OnClickListener positive, negative;
    public void show(){showing=true;last=this;}
    public void dismiss(){showing=false;}
    public void cancel(){dismiss();}
    public Window getWindow(){return null;}
    public void clickPositive(){if(positive!=null)positive.onClick(this,-1);dismiss();}
    public void clickNegative(){if(negative!=null)negative.onClick(this,-2);dismiss();}
    public static final class Builder {
        private final AlertDialog dialog=new AlertDialog();
        public Builder(Context context){}
        public Builder setTitle(CharSequence text){dialog.title=text.toString();return this;}
        public Builder setMessage(CharSequence text){dialog.message=text.toString();return this;}
        public Builder setView(View view){dialog.content=view;return this;}
        public Builder setPositiveButton(CharSequence text,DialogInterface.OnClickListener action){dialog.positive=action;return this;}
        public Builder setNegativeButton(CharSequence text,DialogInterface.OnClickListener action){dialog.negative=action;return this;}
        public AlertDialog create(){return dialog;}
    }
}
