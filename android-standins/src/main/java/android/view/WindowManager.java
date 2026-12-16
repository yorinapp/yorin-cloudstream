// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.view;

public interface WindowManager {
    class LayoutParams extends ViewGroup.LayoutParams {
        public static final int FLAG_DIM_BEHIND = 0x2;
        public static final int FLAG_NOT_FOCUSABLE = 0x8;
        public static final int FLAG_NOT_TOUCHABLE = 0x10;
        public static final int FLAG_LAYOUT_NO_LIMITS = 0x200;

        public int flags;
        public int gravity;
        public float alpha = 1f;
        public float dimAmount = 1f;
        public int x;
        public int y;

        public LayoutParams() {
            super(MATCH_PARENT, MATCH_PARENT);
        }

        public LayoutParams(int width, int height) {
            super(width, height);
        }
    }
}
