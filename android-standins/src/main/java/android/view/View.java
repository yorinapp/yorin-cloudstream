// Yorin stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// Views exist so preference screens' edit-text callbacks and dialogs link; they are never shown or drawn.
package android.view;

import android.content.Context;

public class View {
    public static final int VISIBLE = 0;
    public static final int INVISIBLE = 4;
    public static final int GONE = 8;
    public static final int IMPORTANT_FOR_ACCESSIBILITY_NO = 2;

    private final Context context;
    private boolean enabled = true;
    ViewParent parent;
    private ViewGroup.LayoutParams layoutParams;
    private int paddingLeft, paddingTop, paddingRight, paddingBottom;
    private int visibility = VISIBLE;
    private float translationX, translationY;
    private CharSequence contentDescription;

    public interface OnClickListener {
        void onClick(View v);
    }

    public static class MeasureSpec {
        public static final int UNSPECIFIED = 0;
        public static final int EXACTLY = 1 << 30;
        public static final int AT_MOST = 2 << 30;

        public static int makeMeasureSpec(int size, int mode) {
            return (size & ~(3 << 30)) | (mode & (3 << 30));
        }

        public static int getMode(int measureSpec) {
            return measureSpec & (3 << 30);
        }

        public static int getSize(int measureSpec) {
            return measureSpec & ~(3 << 30);
        }
    }

    public View(Context context) {
        this.context = context;
    }

    public Context getContext() { return context; }
    public android.content.res.Resources getResources() { return context != null ? context.getResources() : android.content.res.Resources.getSystem(); }
    public void setVerticalScrollBarEnabled(boolean enabled) { }
    public void setHorizontalScrollBarEnabled(boolean enabled) { }
    public void setBackgroundColor(int color) { }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public View getRootView() {
        View view = this;
        while (view.parent instanceof View) view = (View) view.parent;
        return view;
    }

    public final ViewParent getParent() { return parent; }
    public ViewGroup.LayoutParams getLayoutParams() { return layoutParams; }
    public void setLayoutParams(ViewGroup.LayoutParams params) { this.layoutParams = params; }
    public int getVisibility() { return visibility; }
    public void setVisibility(int visibility) { this.visibility = visibility; }
    public final int getWidth() { return 0; }
    public final int getHeight() { return 0; }
    public final int getMeasuredWidth() { return 0; }
    public final int getMeasuredHeight() { return 0; }
    public final void measure(int widthMeasureSpec, int heightMeasureSpec) { }
    public void layout(int l, int t, int r, int b) { }
    public void invalidate() { }
    public void requestLayout() { }
    /** Nothing is ever on screen, so nothing posted to a view runs. */
    public boolean post(Runnable action) { return false; }
    public boolean postDelayed(Runnable action, long delayMillis) { return false; }
    public void setOnClickListener(OnClickListener listener) { }
    public void setPadding(int left, int top, int right, int bottom) {
        paddingLeft = left; paddingTop = top; paddingRight = right; paddingBottom = bottom;
    }
    public void setPaddingRelative(int start, int top, int end, int bottom) { setPadding(start, top, end, bottom); }
    public int getPaddingLeft() { return paddingLeft; }
    public int getPaddingTop() { return paddingTop; }
    public int getPaddingRight() { return paddingRight; }
    public int getPaddingBottom() { return paddingBottom; }
    public int getPaddingStart() { return paddingLeft; }
    public int getPaddingEnd() { return paddingRight; }
    public float getTranslationX() { return translationX; }
    public void setTranslationX(float x) { translationX = x; }
    public float getTranslationY() { return translationY; }
    public void setTranslationY(float y) { translationY = y; }
    public CharSequence getContentDescription() { return contentDescription; }
    public void setContentDescription(CharSequence description) { contentDescription = description; }
    public void setImportantForAccessibility(int mode) { }

    @SuppressWarnings("unchecked")
    public <T extends View> T findViewById(int id) { return null; }
}
