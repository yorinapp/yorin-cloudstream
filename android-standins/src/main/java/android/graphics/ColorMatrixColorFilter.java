// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): it holds its values, so extensions can set it up, and drawing fails with a clear message.
package android.graphics;

public class ColorMatrixColorFilter extends ColorFilter {
    private final ColorMatrix matrix;

    public ColorMatrixColorFilter(ColorMatrix matrix) {
        this.matrix = new ColorMatrix(matrix);
    }

    public ColorMatrixColorFilter(float[] array) {
        this.matrix = new ColorMatrix(array);
    }

    public void getColorMatrix(ColorMatrix colorMatrix) {
        colorMatrix.set(matrix);
    }
}
