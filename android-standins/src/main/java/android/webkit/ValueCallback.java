// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.webkit;

public interface ValueCallback<T> {
    void onReceiveValue(T value);
}
