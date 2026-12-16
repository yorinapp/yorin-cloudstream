// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics;

public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public static final int FILTER_BITMAP_FLAG = 2;

    public enum Style { FILL, STROKE, FILL_AND_STROKE }

    public enum Cap { BUTT, ROUND, SQUARE }

    public enum Join { MITER, ROUND, BEVEL }

    public enum Align { LEFT, CENTER, RIGHT }

    public static class FontMetrics {
        public float top;
        public float ascent;
        public float descent;
        public float bottom;
        public float leading;
    }

    private int flags;
    private int color = 0xFF000000;
    private float textSize = 12f;
    private float textScaleX = 1f;
    private float letterSpacing;
    private float strokeWidth;
    private float strokeMiter = 4f;
    private Style style = Style.FILL;
    private Cap strokeCap = Cap.BUTT;
    private Join strokeJoin = Join.MITER;
    private Align textAlign = Align.LEFT;
    private Typeface typeface;
    private ColorFilter colorFilter;

    public Paint() {
    }

    public Paint(int flags) {
        this.flags = flags;
    }

    public Paint(Paint paint) {
        set(paint);
    }

    public void set(Paint src) {
        flags = src.flags; color = src.color; textSize = src.textSize; textScaleX = src.textScaleX;
        letterSpacing = src.letterSpacing; strokeWidth = src.strokeWidth; strokeMiter = src.strokeMiter;
        style = src.style; strokeCap = src.strokeCap; strokeJoin = src.strokeJoin; textAlign = src.textAlign;
        typeface = src.typeface; colorFilter = src.colorFilter;
    }

    public void reset() {
        set(new Paint());
    }

    public int getFlags() { return flags; }
    public void setFlags(int flags) { this.flags = flags; }
    public boolean isAntiAlias() { return (flags & ANTI_ALIAS_FLAG) != 0; }
    public void setAntiAlias(boolean aa) { flags = aa ? flags | ANTI_ALIAS_FLAG : flags & ~ANTI_ALIAS_FLAG; }
    public void setFilterBitmap(boolean filter) { flags = filter ? flags | FILTER_BITMAP_FLAG : flags & ~FILTER_BITMAP_FLAG; }
    public void setDither(boolean dither) { }
    public int getColor() { return color; }
    public void setColor(int color) { this.color = color; }
    public int getAlpha() { return color >>> 24; }
    public void setAlpha(int a) { color = (color & 0x00FFFFFF) | ((a & 0xFF) << 24); }
    public void setARGB(int a, int r, int g, int b) { color = Color.argb(a, r, g, b); }
    public float getTextSize() { return textSize; }
    public void setTextSize(float textSize) { this.textSize = textSize; }
    public float getTextScaleX() { return textScaleX; }
    public void setTextScaleX(float scaleX) { this.textScaleX = scaleX; }
    public float getLetterSpacing() { return letterSpacing; }
    public void setLetterSpacing(float letterSpacing) { this.letterSpacing = letterSpacing; }
    public float getStrokeWidth() { return strokeWidth; }
    public void setStrokeWidth(float width) { this.strokeWidth = width; }
    public float getStrokeMiter() { return strokeMiter; }
    public void setStrokeMiter(float miter) { this.strokeMiter = miter; }
    public Style getStyle() { return style; }
    public void setStyle(Style style) { this.style = style; }
    public Cap getStrokeCap() { return strokeCap; }
    public void setStrokeCap(Cap cap) { this.strokeCap = cap; }
    public Join getStrokeJoin() { return strokeJoin; }
    public void setStrokeJoin(Join join) { this.strokeJoin = join; }
    public Align getTextAlign() { return textAlign; }
    public void setTextAlign(Align align) { this.textAlign = align; }
    public Typeface getTypeface() { return typeface; }
    public Typeface setTypeface(Typeface typeface) { this.typeface = typeface; return typeface; }
    public ColorFilter getColorFilter() { return colorFilter; }
    public ColorFilter setColorFilter(ColorFilter filter) { this.colorFilter = filter; return filter; }

    // Measuring text needs fonts, as drawing does.
    public float measureText(String text) { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public float measureText(CharSequence text, int start, int end) { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public boolean hasGlyph(String string) { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public FontMetrics getFontMetrics() { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public float getFontMetrics(FontMetrics metrics) { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public float getFontSpacing() { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
    public void getTextBounds(String text, int start, int end, Rect bounds) { throw new UnsupportedOperationException(Bitmap.UNSUPPORTED); }
}
