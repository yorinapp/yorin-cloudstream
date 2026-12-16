// Yorin's own example Mihon extension, for the extension host's tests only. It reads a made-up site served by the
// tests on 127.0.0.1 (the address is its "Base URL" setting); it is not, and does not imitate, any real extension.
package app.yorin.example.mihon

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.ParsedHttpSource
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

/** Two languages of the same made-up site, as multi-language extensions do. */
class ExampleFactory : SourceFactory {
    override fun createSources(): List<Source> = listOf(ExampleManga("en"), ExampleManga("ja"))
}

class ExampleManga(override val lang: String) : ParsedHttpSource(), ConfigurableSource {

    override val name = "Example Manga"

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
        .rateLimit(20)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-Example-Client", "1").build())
        }
        .build()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // Popular and latest: HTML lists

    override fun popularMangaRequest(page: Int): Request = GET("$baseUrl/$lang/popular?page=$page", headers)
    override fun popularMangaSelector() = "div.manga"
    override fun popularMangaFromElement(element: Element) = mangaFromElement(element)
    override fun popularMangaNextPageSelector() = "a.next"

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/$lang/latest?page=$page", headers)
    override fun latestUpdatesSelector() = popularMangaSelector()
    override fun latestUpdatesFromElement(element: Element) = mangaFromElement(element)
    override fun latestUpdatesNextPageSelector() = popularMangaNextPageSelector()

    private fun mangaFromElement(element: Element) = SManga.create().apply {
        setUrlWithoutDomain(element.selectFirst("a")!!.absUrl("href"))
        title = element.selectFirst("h3")!!.text()
        thumbnail_url = element.selectFirst("img")?.absUrl("src")
    }

    // Search with filters

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val url = "$baseUrl/$lang/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("page", page.toString())
        filters.forEach { filter ->
            when (filter) {
                is StatusFilter -> url.addQueryParameter("status", STATUSES[filter.state])
                is CompletedOnly -> if (filter.state) url.addQueryParameter("completed", "1")
                is AuthorFilter -> if (filter.state.isNotBlank()) url.addQueryParameter("author", filter.state)
                is GenreGroup -> filter.state.forEach { genre ->
                    when {
                        genre.isIncluded() -> url.addQueryParameter("genre", genre.name)
                        genre.isExcluded() -> url.addQueryParameter("exclude", genre.name)
                    }
                }
                is SortFilter -> filter.state?.let {
                    url.addQueryParameter("sort", SORTS[it.index])
                    url.addQueryParameter("asc", it.ascending.toString())
                }
                else -> Unit
            }
        }
        return GET(url.build(), headers)
    }

    override fun searchMangaSelector() = popularMangaSelector()
    override fun searchMangaFromElement(element: Element) = mangaFromElement(element)
    override fun searchMangaNextPageSelector() = popularMangaNextPageSelector()

    override fun getFilterList() = FilterList(
        Filter.Header("Filters apply to the search"),
        StatusFilter(),
        CompletedOnly(),
        AuthorFilter(),
        Filter.Separator(),
        GenreGroup(GENRES.map { Genre(it) }),
        SortFilter(),
    )

    private class StatusFilter : Filter.Select<String>("Status", arrayOf("Any", "Ongoing", "Completed"))
    private class CompletedOnly : Filter.CheckBox("Completed only")
    private class AuthorFilter : Filter.Text("Author")
    private class Genre(name: String) : Filter.TriState(name)
    private class GenreGroup(genres: List<Genre>) : Filter.Group<Genre>("Genres", genres)
    private class SortFilter : Filter.Sort("Sort", arrayOf("Title", "Updated"), Selection(1, false))

    // Details and chapters: one page, reached through a redirect

    override fun mangaDetailsParse(document: Document) = SManga.create().apply {
        title = document.selectFirst("h1")!!.text()
        author = document.selectFirst(".author")?.text()
        artist = document.selectFirst(".artist")?.text()
        description = document.selectFirst(".description")?.text()
        genre = document.select(".genre").joinToString { it.text() }
        status = when (document.selectFirst(".status")?.text()) {
            "Ongoing" -> SManga.ONGOING
            "Completed" -> SManga.COMPLETED
            else -> SManga.UNKNOWN
        }
        thumbnail_url = document.selectFirst("img.cover")?.absUrl("src")
    }

    override fun chapterListSelector() = "li.chapter"

    override fun chapterFromElement(element: Element) = SChapter.create().apply {
        setUrlWithoutDomain(element.selectFirst("a")!!.absUrl("href"))
        name = element.selectFirst("a")!!.text()
        chapter_number = element.attr("data-number").toFloatOrNull() ?: -1f
        date_upload = DATE.parse(element.selectFirst(".date")!!.text())?.time ?: 0L
        scanlator = if (preferences.getBoolean(PREF_SCANLATOR, true)) element.selectFirst(".group")?.text() else null
    }

    // Pages: direct images, and one page whose image address is on its own page

    override fun pageListParse(document: Document): List<Page> = document.select(".page").mapIndexed { i, e ->
        if (e.tagName() == "img") Page(i, imageUrl = e.absUrl("src")) else Page(i, url = e.absUrl("href"))
    }

    override fun imageUrlParse(document: Document): String = document.selectFirst("img#image")!!.absUrl("src")

    // Settings

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        EditTextPreference(screen.context).apply {
            key = PREF_BASE_URL
            title = "Base URL"
            summary = "The address of the example site"
            dialogTitle = "Base URL"
            setDefaultValue(DEFAULT_BASE_URL)
            setOnPreferenceChangeListener { _, newValue -> (newValue as String).startsWith("http") }
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_QUALITY
            title = "Image quality"
            entries = arrayOf("High", "Low")
            entryValues = arrayOf("high", "low")
            setDefaultValue("high")
            summary = "%s"
        }.also(screen::addPreference)

        SwitchPreferenceCompat(screen.context).apply {
            key = PREF_SCANLATOR
            title = "Show scanlators"
            setDefaultValue(true)
        }.also(screen::addPreference)
    }

    // The search results page answers in the same form as popular.
    override fun searchMangaParse(response: Response): MangasPage {
        val document = response.asJsoup()
        val mangas = document.select(searchMangaSelector()).map(::searchMangaFromElement)
        return MangasPage(mangas, document.selectFirst(searchMangaNextPageSelector()) != null)
    }

    companion object {
        const val PREF_BASE_URL = "base_url"
        const val PREF_QUALITY = "quality"
        const val PREF_SCANLATOR = "scanlator"
        const val DEFAULT_BASE_URL = "http://127.0.0.1:9"
        private val STATUSES = arrayOf("any", "ongoing", "completed")
        private val SORTS = arrayOf("title", "updated")
        private val GENRES = listOf("Action", "Comedy")
        private val DATE = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }
}
