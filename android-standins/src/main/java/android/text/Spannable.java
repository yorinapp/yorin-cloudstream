// Yorin stand-in for the Android interface of the same name: text with markup; the host keeps only the text.
package android.text;

public interface Spannable extends Spanned {
    void setSpan(Object what, int start, int end, int flags);

    void removeSpan(Object what);
}
