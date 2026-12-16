// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.content;

public class ActivityNotFoundException extends RuntimeException {
    public ActivityNotFoundException() {
    }

    public ActivityNotFoundException(String name) {
        super(name);
    }
}
