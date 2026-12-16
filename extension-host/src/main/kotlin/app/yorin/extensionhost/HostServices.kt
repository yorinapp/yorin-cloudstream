package app.yorin.extensionhost

import android.app.Application
import android.content.Context
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.JavaScriptEngine
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import java.security.Security
import org.bouncycastle.jce.provider.BouncyCastleProvider
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addFactory

/**
 * What extensions look up with Injekt (`Injekt.get<NetworkHelper>()`, `Injekt.get<Application>()`, `Injekt.get<Json>()`,
 * `Injekt.get<ProtoBuf>()`, `Injekt.get<JavaScriptEngine>()`: what Mihon's and Aniyomi's apps register). Injekt's scope is process-wide, so the lookups answer with the services of the host started last: one host
 * per process.
 */
internal object HostServices {
    @Volatile lateinit var application: Application
    @Volatile lateinit var network: NetworkHelper
    @Volatile lateinit var json: Json

    private var registered = false

    @OptIn(ExperimentalSerializationApi::class)
    @Synchronized
    fun install(application: Application, network: NetworkHelper, json: Json) {
        this.application = application
        this.network = network
        this.json = json
        if (registered) return
        // Android's ciphers: BouncyCastle's, after the JDK's own
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) Security.addProvider(BouncyCastleProvider())
        Injekt.addFactory<Application> { HostServices.application }
        Injekt.addFactory<Context> { HostServices.application }
        Injekt.addFactory<NetworkHelper> { HostServices.network }
        Injekt.addFactory<Json> { HostServices.json }
        Injekt.addFactory<ProtoBuf> { ProtoBuf }
        Injekt.addFactory<JavaScriptEngine> { JavaScriptEngine(HostServices.application) }
        registered = true
    }
}
