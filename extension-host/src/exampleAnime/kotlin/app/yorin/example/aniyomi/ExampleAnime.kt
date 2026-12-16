// Yorin's own example Aniyomi extension, for the extension host's and the server's tests only. It reads a made-up site
// served by the tests on 127.0.0.1 (the address is its "Base URL" setting); it is not, and does not imitate, any real
// extension.
package app.yorin.example.aniyomi

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Two languages of the same made-up site, through a factory as multi-language extensions do. */
class ExampleAnimeFactory : AnimeSourceFactory {
    override fun createSources(): List<AnimeSource> = listOf(ExampleAnime("en"), ExampleAnime("ja"))
}

/**
 * Written the lib 14 way: Jsoup selectors, the episode's videos from its page (`videoListParse`), a player page for a
 * video without a stream address (`videoUrlParse`), and the preferred quality first (`sort()`).
 */
class ExampleAnime(override val lang: String) : ParsedAnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "Example Anime"

    override val supportsLatest = true

    // Extensions often look up the application like this instead of getSourcePreferences().
    private val preferences: SharedPreferences =
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)

    // The same file as the API's default. Built at min API 21 like real extensions, the dex becomes Java 6 classes
    // through dex2jar, where a call to the interface's default (invoke-super) can't be expressed; real extensions reach
    // the default through extensions-lib's DefaultImpls instead.
    override fun getSourcePreferences(): SharedPreferences = preferences

    override val baseUrl: String
        get() = preferences.getString(PREF_BASE_URL, DEFAULT_BASE_URL)!!.trimEnd('/')

    override val client: OkHttpClient = network.client.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-Example-Client", "1").build())
        }
        .build()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    /** What a player must send to the cdn, carried by each video. */
    private val videoHeaders: Headers get() = headers.newBuilder().add("X-Example-Stream", "1").build()

    // Popular and latest

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/popular?page=$page", headers)
    override fun popularAnimeSelector() = "div.anime"
    override fun popularAnimeFromElement(element: Element) = animeFromElement(element)
    override fun popularAnimeNextPageSelector() = "a.next"

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/latest?page=$page", headers)
    override fun latestUpdatesSelector() = popularAnimeSelector()
    override fun latestUpdatesFromElement(element: Element) = animeFromElement(element)
    override fun latestUpdatesNextPageSelector() = popularAnimeNextPageSelector()

    private fun animeFromElement(element: Element) = SAnime.create().apply {
        setUrlWithoutDomain(element.selectFirst("a")!!.absUrl("href"))
        title = element.selectFirst("h3")!!.text()
        thumbnail_url = element.selectFirst("img")?.absUrl("src")
    }

    // Search with filters

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = "$baseUrl/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("page", page.toString())
        filters.forEach { filter ->
            when (filter) {
                is TypeFilter -> url.addQueryParameter("type", TYPES[filter.state].lowercase())
                is DubbedOnly -> if (filter.state) url.addQueryParameter("dub", "1")
                is TagGroup -> filter.state.forEach { tag ->
                    when {
                        tag.isIncluded() -> url.addQueryParameter("tag", tag.name)
                        tag.isExcluded() -> url.addQueryParameter("without", tag.name)
                    }
                }
                is SortFilter -> filter.state?.let {
                    url.addQueryParameter("sort", SORTS[it.index].lowercase())
                    url.addQueryParameter("asc", it.ascending.toString())
                }
                else -> Unit
            }
        }
        return GET(url.build(), headers)
    }

    override fun searchAnimeSelector() = popularAnimeSelector()
    override fun searchAnimeFromElement(element: Element) = animeFromElement(element)
    override fun searchAnimeNextPageSelector() = popularAnimeNextPageSelector()

    override fun getFilterList() = AnimeFilterList(
        AnimeFilter.Header("Filters apply to the search"),
        TypeFilter(),
        DubbedOnly(),
        AnimeFilter.Separator(),
        TagGroup(TAGS.map { Tag(it) }),
        SortFilter(),
    )

    private class TypeFilter : AnimeFilter.Select<String>("Type", TYPES)
    private class DubbedOnly : AnimeFilter.CheckBox("Dubbed only")
    private class Tag(name: String) : AnimeFilter.TriState(name)
    private class TagGroup(tags: List<Tag>) : AnimeFilter.Group<Tag>("Tags", tags)
    private class SortFilter : AnimeFilter.Sort("Sort", SORTS, Selection(1, false))

    // Details and episodes

    override fun animeDetailsParse(document: Document) = SAnime.create().apply {
        title = document.selectFirst("h1")!!.text()
        thumbnail_url = document.selectFirst("img.cover")?.absUrl("src")
        author = document.selectFirst("span.studio")?.text()
        description = document.selectFirst("p.description")?.text()
        genre = document.select("span.genre").joinToString { it.text() }
        status = when (document.selectFirst("span.status")?.text()) {
            "Ongoing" -> SAnime.ONGOING
            "Completed" -> SAnime.COMPLETED
            else -> SAnime.UNKNOWN
        }
    }

    override fun episodeListSelector() = "li.episode"

    override fun episodeFromElement(element: Element) = SEpisode.create().apply {
        val link = element.selectFirst("a")!!
        setUrlWithoutDomain(link.absUrl("href"))
        name = link.text()
        episode_number = element.attr("data-number").toFloat()
        date_upload = DATE_FORMAT.parse(element.selectFirst("span.date")!!.text())!!.time
    }

    // Videos: the episode page lists them; a video with only a player page gets its stream from videoUrlParse.

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val subtitles = document.select("track[kind=subtitles]").map { Track(it.absUrl("src"), it.attr("srclang")) }
        val audio = document.select("audio").map { Track(it.absUrl("src"), it.attr("data-lang")) }
        return document.select("div.video").map { element ->
            val quality = element.attr("data-quality")
            val stream = element.attr("data-src").takeIf { it.isNotEmpty() }
            val page = element.absUrl("data-page").takeIf { it.isNotEmpty() } ?: stream!!
            Video(page, quality, stream, videoHeaders, subtitles, audio)
        }
    }

    override fun videoUrlParse(document: Document): String = document.selectFirst("video source")!!.absUrl("src")

    /** The preferred quality first, then the higher ones. */
    override fun List<Video>.sort(): List<Video> {
        val preferred = preferences.getString(PREF_QUALITY, DEFAULT_QUALITY)!!
        return sortedWith(
            compareByDescending<Video> { it.quality == preferred }
                .thenByDescending { it.quality.removeSuffix("p").toIntOrNull() ?: 0 },
        )
    }

    // Settings

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        EditTextPreference(screen.context).apply {
            key = PREF_BASE_URL
            title = "Base URL"
            summary = "The example site's address"
            setDefaultValue(DEFAULT_BASE_URL)
            setOnPreferenceChangeListener { _, value -> (value as String).startsWith("http") }
        }.also(screen::addPreference)
        ListPreference(screen.context).apply {
            key = PREF_QUALITY
            title = "Preferred quality"
            entries = QUALITIES
            entryValues = QUALITIES
            setDefaultValue(DEFAULT_QUALITY)
            summary = "%s"
        }.also(screen::addPreference)
    }

    companion object {
        const val PREF_BASE_URL = "base_url"
        const val DEFAULT_BASE_URL = "https://example.org"
        const val PREF_QUALITY = "preferred_quality"
        const val DEFAULT_QUALITY = "720p"
        val QUALITIES = arrayOf("1080p", "720p", "480p")
        val TYPES = arrayOf("Any", "Series", "Movie")
        val TAGS = listOf("Action", "Comedy")
        val SORTS = arrayOf("Title", "Updated")

        private val DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }
}
