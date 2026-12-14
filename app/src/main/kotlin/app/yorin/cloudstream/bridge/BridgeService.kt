package app.yorin.cloudstream.bridge

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder

/**
 * Bound by Yorin while it may use the bridge. The service has no methods of its own: binding keeps the process
 * and the server alive, and the handshake is the content provider. The manifest guards it with the signature
 * permission.
 */
class BridgeService : Service() {
    private val binder = Binder()

    override fun onBind(intent: Intent?): IBinder {
        BridgeRuntime.bound(applicationContext)
        return binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        BridgeRuntime.unbound()
        return false
    }
}
