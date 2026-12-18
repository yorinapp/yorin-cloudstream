package app.yorin.server.cloudstream

import com.lagradost.cloudstream3.app
import okhttp3.Headers.Companion.toHeaders
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * NewPipe's HTTP side, as the CloudStream app sets it up at start: YouTube extensions call NewPipe's extractor and
 * fail with "downloader is null" without it. Requests go through CloudStream's client (on the iPhone, URLSession).
 */
class NewPipeDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val headers = request.headers().mapValues { it.value.joinToString(",") }.toMutableMap()
        headers.putIfAbsent("User-Agent", USER_AGENT)
        val body = request.dataToSend()?.toRequestBody()
        val call = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .headers(headers.toHeaders())
            .build()
        app.baseClient.newCall(call).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string(),
                response.request.url.toString(),
            )
        }
    }

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        /** Once per process, after CloudStream's client is built. */
        fun install() {
            try {
                NewPipe.init(NewPipeDownloader())
                android.util.Log.i("NewPipeDownloader", "NewPipe ready: ${NewPipe.getDownloader() != null}")
            } catch (t: Throwable) {
                android.util.Log.e("NewPipeDownloader", "NewPipe could not be set up", t)
            }
        }
    }
}
