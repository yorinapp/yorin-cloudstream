// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.widget;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;

public class ImageView extends View {
    private Drawable drawable;

    public ImageView(Context context) {
        super(context);
    }

    public void setImageDrawable(Drawable drawable) { this.drawable = drawable; }
    public Drawable getDrawable() { return drawable; }
}
