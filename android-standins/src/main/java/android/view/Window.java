// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.view;

import android.graphics.drawable.Drawable;

public class Window {
    private WindowManager.LayoutParams attributes = new WindowManager.LayoutParams();

    public void addFlags(int flags) { }
    public void clearFlags(int flags) { }
    public void setFlags(int flags, int mask) { }
    public WindowManager.LayoutParams getAttributes() { return attributes; }
    public void setAttributes(WindowManager.LayoutParams a) { attributes = a; }
    public void setBackgroundDrawable(Drawable drawable) { }
    public void setDimAmount(float amount) { }
    public void setLayout(int width, int height) { }
    public void setGravity(int gravity) { }
    public void setSoftInputMode(int mode) { }
}
