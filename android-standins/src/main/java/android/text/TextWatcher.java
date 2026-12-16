// Yorin stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.text;

public interface TextWatcher {
    void beforeTextChanged(CharSequence s, int start, int count, int after);

    void onTextChanged(CharSequence s, int start, int before, int count);

    void afterTextChanged(Editable s);
}
