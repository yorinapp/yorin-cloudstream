package app.yorin.cloudstream.engine

import app.yorin.cloudstream.admin.ApiException
import com.lagradost.cloudstream3.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Network access of the engine: repository files and `.cs3` downloads. */
interface Fetcher {
    suspend fun text(url: String): String

    /** Downloads [url] to [dest], failing when it is larger than [maxBytes]. Returns the SHA-256 as lower-case hex. */
    suspend fun download(url: String, dest: File, maxBytes: Long): String
}

/** [Fetcher] over CloudStream's shared OkHttp client (`app.baseClient`), so DNS and TLS behave as in CloudStream. */
class OkHttpFetcher : Fetcher {
    override suspend fun text(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        try {
            app.baseClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ApiException(502, "HTTP ${response.code} for $url")
                val body = response.body
                if (body.contentLength() > MAX_TEXT_BYTES) throw ApiException(502, "response too large: $url")
                body.string()
            }
        } catch (e: IOException) {
            throw ApiException(502, "cannot reach $url: ${e.message}")
        }
    }

    override suspend fun download(url: String, dest: File, maxBytes: Long): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            app.baseClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ApiException(502, "HTTP ${response.code} for $url")
                val body = response.body
                if (body.contentLength() > maxBytes) throw ApiException(502, "extension is larger than ${maxBytes / (1024 * 1024)} MB")
                dest.parentFile?.mkdirs()
                var total = 0L
                body.byteStream().use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > maxBytes) throw ApiException(502, "extension is larger than ${maxBytes / (1024 * 1024)} MB")
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            dest.delete()
            throw ApiException(502, "download failed: ${e.message}")
        } catch (e: ApiException) {
            dest.delete()
            throw e
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MAX_TEXT_BYTES = 8L * 1024 * 1024
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) YorinCloudStreamAddon"
    }
}
