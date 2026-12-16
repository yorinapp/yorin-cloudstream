// Yorin's own example Aniyomi extension, for the extension host's and the server's tests only (see ExampleAnime.kt).
package app.yorin.example.aniyomi

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The same made-up site written the lib 16 way, built into its own APK (lib 16): an episode has hosters, one with its
 * videos inline, one lazy whose page lists them (`videoListParse(response, hoster)`), one whose page fails; videos
 * of the lazy hoster are resolved on demand (`resolveVideo`, which refuses one) and ordered by `sortVideos()`.
 */
class ExampleHosters : AnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "Example Hosters"

    override val lang = "en"

    override val supportsLatest = false

    private val preferences: SharedPreferences =
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)

    // The same file as the API's default. Built at min API 21 like real extensions, the dex becomes Java 6 classes
    // through dex2jar, where a call to the interface's default (invoke-super) can't be expressed; real extensions reach
    // the default through extensions-lib's DefaultImpls instead.
    override fun getSourcePreferences(): SharedPreferences = preferences

    override val baseUrl: String
        get() = preferences.getString(ExampleAnime.PREF_BASE_URL, ExampleAnime.DEFAULT_BASE_URL)!!.trimEnd('/')

    override val client: OkHttpClient = network.client.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-Example-Client", "1").build())
        }
        .build()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder().add("Referer", "$baseUrl/")

    private val videoHeaders: Headers get() = headers.newBuilder().add("X-Example-Stream", "1").build()

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/popular?page=$page", headers)

    override fun popularAnimeParse(response: Response) = list(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request =
        GET("$baseUrl/search?q=$query&page=$page", headers)

    override fun searchAnimeParse(response: Response) = list(response)

    private fun list(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select("div.anime").map { element ->
            SAnime.create().apply {
                setUrlWithoutDomain(element.selectFirst("a")!!.absUrl("href"))
                title = element.selectFirst("h3")!!.text()
                thumbnail_url = element.selectFirst("img")?.absUrl("src")
            }
        }
        return AnimesPage(animes, document.selectFirst("a.next") != null)
    }

    override fun animeDetailsParse(response: Response) = SAnime.create().apply {
        val document = response.asJsoup()
        title = document.selectFirst("h1")!!.text()
        thumbnail_url = document.selectFirst("img.cover")?.absUrl("src")
        background_url = document.selectFirst("img.banner")?.absUrl("src")
        description = document.selectFirst("p.description")?.text()
    }

    override fun episodeListParse(response: Response): List<SEpisode> =
        response.asJsoup().select("li.episode").map { element ->
            SEpisode.create().apply {
                val link = element.selectFirst("a")!!
                setUrlWithoutDomain(link.absUrl("href"))
                name = link.text()
                episode_number = element.attr("data-number").toFloat()
                fillermark = element.hasClass("filler")
            }
        }

    override fun hosterListRequest(episode: SEpisode): Request =
        GET("$baseUrl/hosters/${episode.url.substringAfterLast('/')}", headers)

    override fun hosterListParse(response: Response): List<Hoster> =
        response.asJsoup().select("div.hoster").map { element ->
            val name = element.attr("data-name")
            val url = element.absUrl("data-url")
            if (url.isEmpty()) {
                val videos = element.select("source").map {
                    Video(videoUrl = it.attr("src"), videoTitle = "$name ${it.attr("data-quality")}", headers = videoHeaders, initialized = true)
                }
                Hoster(hosterName = name, videoList = videos)
            } else {
                Hoster(hosterUrl = url, hosterName = name, lazy = true)
            }
        }

    override fun videoListParse(response: Response, hoster: Hoster): List<Video> =
        response.asJsoup().select("source").map {
            val stream = it.attr("src")
            Video(
                videoUrl = stream,
                videoTitle = "${hoster.hosterName} ${it.attr("data-quality")}",
                headers = videoHeaders,
                internalData = it.attr("data-resolve"),
                initialized = stream.isNotEmpty(),
            )
        }

    override suspend fun resolveVideo(video: Video): Video? = when {
        video.initialized -> video
        video.internalData == "gone" -> null
        else -> video.copy(videoUrl = video.internalData, initialized = true)
    }

    /** The highest quality first. */
    override fun List<Video>.sortVideos(): List<Video> =
        sortedByDescending { it.videoTitle.substringAfterLast(' ').removeSuffix("p").toIntOrNull() ?: 0 }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        EditTextPreference(screen.context).apply {
            key = ExampleAnime.PREF_BASE_URL
            title = "Base URL"
            setDefaultValue(ExampleAnime.DEFAULT_BASE_URL)
        }.also(screen::addPreference)
    }
}
