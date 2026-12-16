package app.yorin.cloudstream.bridge

import android.content.Context
import android.util.Log
import app.yorin.cloudstream.BuildConfig
import app.yorin.cloudstream.admin.AdminApi
import app.yorin.cloudstream.engine.DexPluginLoader
import app.yorin.cloudstream.engine.Engine
import app.yorin.cloudstream.engine.OkHttpFetcher
import app.yorin.cloudstream.repo.StateStore
import app.yorin.cloudstream.server.CompanionServer
import app.yorin.cloudstream.server.Router
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.network.initClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.security.SecureRandom
import java.util.Base64

/**
 * The process-wide state of the companion: the engine, the token (new on every process start) and the server,
 * which runs while a client is bound to [BridgeService] and for a short while after a handshake.
 */
object BridgeRuntime {
    private const val TAG = "BridgeRuntime"
    private const val IDLE_STOP_MS = 2 * 60_000L

    val token: String = ByteArray(32).also { SecureRandom().nextBytes(it) }.let {
        Base64.getUrlEncoder().withoutPadding().encodeToString(it)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var initialized = false
    private lateinit var engineInstance: Engine
    private var server: CompanionServer? = null
    private var bound = 0
    private var idleGeneration = 0

    val engine: Engine get() = engineInstance

    @Synchronized
    private fun init(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        app.initClient(appContext)
        engineInstance = Engine(
            store = StateStore(File(appContext.filesDir, "state.json")),
            fetcher = OkHttpFetcher(),
            loader = DexPluginLoader(appContext),
            extensionsDir = File(appContext.filesDir, "extensions"),
        )
        scope.launch { engineInstance.start() }
        initialized = true
    }

    /** Starts the server if it isn't running and returns its port. */
    @Synchronized
    fun ensureStarted(context: Context): Int {
        init(context)
        server?.let { if (it.isAlive) return it.listeningPort }
        val baseUrl = { "http://${CompanionServer.LOOPBACK}:${server?.listeningPort}/$token" }
        val router = Router(token, engineInstance, AdminApi(engineInstance, BuildConfig.VERSION_NAME, baseUrl))
        val started = CompanionServer(router).also { it.start(fi.iki.elonen.NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        server = started
        Log.i(TAG, "Server on ${CompanionServer.LOOPBACK}:${started.listeningPort}")
        scheduleIdleStop()
        return started.listeningPort
    }

    @Synchronized
    fun bound(context: Context) {
        ensureStarted(context)
        bound++
        idleGeneration++
    }

    @Synchronized
    fun unbound() {
        bound = (bound - 1).coerceAtLeast(0)
        if (bound == 0) scheduleIdleStop()
    }

    @Synchronized
    private fun scheduleIdleStop() {
        if (bound > 0) return
        val generation = ++idleGeneration
        scope.launch {
            delay(IDLE_STOP_MS)
            synchronized(this@BridgeRuntime) {
                if (generation == idleGeneration && bound == 0) {
                    server?.stop()
                    server = null
                    Log.i(TAG, "Server stopped (nothing bound)")
                }
            }
        }
    }
}
