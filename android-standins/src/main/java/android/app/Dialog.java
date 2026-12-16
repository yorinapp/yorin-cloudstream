// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.app;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.view.Window;

public class Dialog implements DialogInterface {
    static final String UNSUPPORTED = "This extension shows Android UI (a dialog), which the Yorin extension host does not have";

    private final Context context;
    private final Window window = new Window();

    public Dialog(Context context) {
        this.context = context;
    }

    public Dialog(Context context, int themeResId) {
        this.context = context;
    }

    public final Context getContext() { return context; }
    public Window getWindow() { return window; }
    public boolean isShowing() { return false; }
    public void setContentView(View view) { }
    public void setTitle(CharSequence title) { }
    public void setCancelable(boolean flag) { }
    public void setCanceledOnTouchOutside(boolean cancel) { }
    public void setOnCancelListener(OnCancelListener listener) { }
    public void setOnDismissListener(OnDismissListener listener) { }

    public void show() {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override public void cancel() { }
    @Override public void dismiss() { }
}
