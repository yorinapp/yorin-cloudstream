// Yorin stand-in for the Android class of the same name: the text, with spans kept but never drawn.
package android.text;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

public class SpannableString implements Spannable {
    private final String text;
    private final List<Object[]> spans = new ArrayList<>();

    public SpannableString(CharSequence source) {
        this.text = source.toString();
    }

    public static SpannableString valueOf(CharSequence source) {
        return source instanceof SpannableString ? (SpannableString) source : new SpannableString(source);
    }

    @Override
    public void setSpan(Object what, int start, int end, int flags) {
        removeSpan(what);
        spans.add(new Object[] {what, start, end, flags});
    }

    @Override
    public void removeSpan(Object what) {
        spans.removeIf(s -> s[0] == what);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T[] getSpans(int start, int end, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Object[] s : spans) {
            if (type.isInstance(s[0]) && (int) s[1] <= end && (int) s[2] >= start) out.add((T) s[0]);
        }
        return out.toArray((T[]) Array.newInstance(type, 0));
    }

    private Object[] find(Object tag) {
        for (Object[] s : spans) if (s[0] == tag) return s;
        return null;
    }

    @Override
    public int getSpanStart(Object tag) {
        Object[] s = find(tag);
        return s == null ? -1 : (int) s[1];
    }

    @Override
    public int getSpanEnd(Object tag) {
        Object[] s = find(tag);
        return s == null ? -1 : (int) s[2];
    }

    @Override
    public int getSpanFlags(Object tag) {
        Object[] s = find(tag);
        return s == null ? 0 : (int) s[3];
    }

    @Override
    public int nextSpanTransition(int start, int limit, Class type) {
        int next = limit;
        for (Object[] s : spans) {
            if (type != null && !type.isInstance(s[0])) continue;
            int a = (int) s[1], b = (int) s[2];
            if (a > start && a < next) next = a;
            if (b > start && b < next) next = b;
        }
        return next;
    }

    @Override
    public int length() {
        return text.length();
    }

    @Override
    public char charAt(int index) {
        return text.charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return text.subSequence(start, end);
    }

    @Override
    public String toString() {
        return text;
    }
}
