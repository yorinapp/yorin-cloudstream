// Derived from recloudstream/cloudstream (GPL-3.0), commit 2c2029a1a7, app/src/main/java/com/lagradost/cloudstream3/CommonActivity.kt
// Only the parts extensions call: the current activity and showToast. Yorin Server has no activity, so toasts go
// to the log.
package com.lagradost.cloudstream3

import android.app.Activity
import android.util.Log
import java.lang.ref.WeakReference

object CommonActivity {

    private var _activity: WeakReference<Activity>? = null
    var activity
        get() = _activity?.get()
        private set(value) {
            _activity = WeakReference(value)
        }

    fun setActivityInstance(newActivity: Activity?) {
        activity = newActivity
    }

    fun showToast(message: Int, duration: Int? = null) {
        Log.i("Toast", "#$message")
    }

    fun showToast(message: String?, duration: Int? = null) {
        if (message != null) Log.i("Toast", message.trim())
    }

    fun showToast(act: Activity?, message: Int, duration: Int? = null) {
        showToast(message, duration)
    }

    /** duration is Toast.LENGTH_SHORT if null*/
    fun showToast(act: Activity?, message: String?, duration: Int? = null) {
        showToast(message, duration)
    }
}
