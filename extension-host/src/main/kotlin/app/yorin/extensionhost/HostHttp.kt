package app.yorin.extensionhost

import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * How the host reaches the network: one request, one response, no redirects followed and no cookies kept (the host
 * does both, with the extension's cookie jar). Yorin Server uses [OkHttpHostHttp]; the iPhone runtime routes it to
 * URLSession. Every request of the host and of its extensions' clients goes through it (see [HostHttpInterceptor]).
 */
fun interface HostHttp {
    /** Throws [IOException] when there is no answer. */
    @Throws(IOException::class)
    fun execute(request: HostRequest): HostResponse
}

class HostRequest(
    val method: String,
    val url: String,
    /** In order; names may repeat. */
    val headers: List<Pair<String, String>>,
    val body: ByteArray?,
    val timeoutMillis: Long,
)

class HostResponse(
    val code: Int,
    val message: String,
    /** In order; names may repeat. Content-Encoding is already undone, as URLSession and OkHttp do. */
    val headers: List<Pair<String, String>>,
    val body: ByteArray,
)

/** [HostHttp] over OkHttp, for the JVM. */
class OkHttpHostHttp(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build(),
) : HostHttp {

    override fun execute(request: HostRequest): HostResponse {
        val headers = request.headers.flatMap { listOf(it.first, it.second) }.toTypedArray()
        val contentType = request.headers.lastOrNull { it.first.equals("Content-Type", true) }?.second
        val body = request.body?.toRequestBody(contentType?.toMediaTypeOrNull())
            ?: if (request.method in BODY_METHODS) ByteArray(0).toRequestBody() else null
        val okRequest = Request.Builder()
            .url(request.url)
            .headers(Headers.headersOf(*headers))
            .method(request.method, body)
            .build()
        val call = client.newBuilder().callTimeout(request.timeoutMillis, TimeUnit.MILLISECONDS).build().newCall(okRequest)
        call.execute().use { response ->
            return HostResponse(
                code = response.code,
                message = response.message,
                headers = response.headers.map { it.first to it.second },
                body = response.body.bytes(),
            )
        }
    }

    private companion object {
        val BODY_METHODS = setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
    }
}
