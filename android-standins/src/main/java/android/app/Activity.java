// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// There is never an activity on the server; extensions get null from CommonActivity.activity.
package android.app;

import android.content.ContextWrapper;

public class Activity extends ContextWrapper {
    public Activity() {
        super(null);
    }

    protected void onCreate(android.os.Bundle savedInstanceState) {
    }

    public android.content.Intent getIntent() {
        return new android.content.Intent();
    }

    public final Application getApplication() {
        return null;
    }

    public void finish() {
    }

    public boolean isFinishing() {
        return true;
    }

    public boolean isDestroyed() {
        return true;
    }

    public void runOnUiThread(Runnable action) {
        action.run();
    }
}
