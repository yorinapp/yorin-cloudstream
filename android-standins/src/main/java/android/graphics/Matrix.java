// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): it holds its values, so extensions can set it up, and drawing fails with a clear message.
package android.graphics;

public class Matrix {
    private final float[] values = new float[9];

    public Matrix() {
        reset();
    }

    public Matrix(Matrix src) {
        System.arraycopy(src.values, 0, values, 0, 9);
    }

    public void reset() {
        java.util.Arrays.fill(values, 0f);
        values[0] = values[4] = values[8] = 1f;
    }

    public void getValues(float[] out) {
        System.arraycopy(values, 0, out, 0, 9);
    }

    public void setValues(float[] in) {
        System.arraycopy(in, 0, values, 0, 9);
    }

    public boolean isIdentity() {
        return values[0] == 1f && values[1] == 0f && values[2] == 0f && values[3] == 0f && values[4] == 1f
            && values[5] == 0f && values[6] == 0f && values[7] == 0f && values[8] == 1f;
    }

    private boolean post(float a, float b, float c, float d, float e, float f) {
        // this = [a b c; d e f; 0 0 1] * this
        float[] m = values.clone();
        for (int col = 0; col < 3; col++) {
            values[col] = a * m[col] + b * m[3 + col] + c * m[6 + col];
            values[3 + col] = d * m[col] + e * m[3 + col] + f * m[6 + col];
        }
        return true;
    }

    public boolean postTranslate(float dx, float dy) {
        return post(1, 0, dx, 0, 1, dy);
    }

    public boolean postScale(float sx, float sy) {
        return post(sx, 0, 0, 0, sy, 0);
    }

    public boolean postScale(float sx, float sy, float px, float py) {
        return post(sx, 0, px - sx * px, 0, sy, py - sy * py);
    }

    public void setTranslate(float dx, float dy) {
        reset();
        postTranslate(dx, dy);
    }

    public void setScale(float sx, float sy) {
        reset();
        postScale(sx, sy);
    }
}
