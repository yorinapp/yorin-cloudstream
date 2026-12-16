package com.example.cs3

import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Serves site/ (the fictional example site) on a random local port and runs the provider against it. */
class ExampleProviderTest {
    private lateinit var server: NanoHTTPD
    private lateinit var provider: ExampleProvider

    @Before
    fun start() {
        val root = File("site").absoluteFile
        server = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response {
                val file = File(root, session.uri.trimStart('/'))
                return if (file.isFile && file.canonicalPath.startsWith(root.canonicalPath)) {
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", file.readText())
                } else {
                    newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "not found")
                }
            }
        }
        server.start()
        provider = ExampleProvider().apply { mainUrl = "http://127.0.0.1:${server.listeningPort}" }
    }

    @After
    fun stop() = server.stop()

    private fun row(index: Int) = provider.mainPage[index].let { MainPageRequest(it.name, it.data, it.horizontalImages) }

    @Test
    fun mainPageRowsAndPages() = runBlocking {
        val first = provider.getMainPage(1, row(0))
        assertEquals(listOf("Sample Movie One", "Sample Movie Two"), first.items.single().list.map { it.name })
        assertTrue(first.hasNext)
        val second = provider.getMainPage(2, row(0))
        assertEquals(listOf("Sample Movie Three", "Sample Movie Four"), second.items.single().list.map { it.name })

        val series = provider.getMainPage(1, row(1)).items.single().list.single()
        assertEquals(TvType.TvSeries, series.type)
        assertEquals("${provider.mainUrl}/title/series-1.html", series.url)
        assertEquals("${provider.mainUrl}/img/s1.jpg", series.posterUrl)
    }

    @Test
    fun searchMatchesTitles() = runBlocking {
        val results = provider.search("series", 1).items
        assertEquals(listOf("Sample Series One"), results.map { it.name })
        assertEquals(2, provider.search("movie t", 1).items.size)
        assertTrue(provider.search("zzz", 1).items.isEmpty())
    }

    @Test
    fun loadMovie() = runBlocking {
        val r = provider.load("${provider.mainUrl}/title/movie-1.html") as MovieLoadResponse
        assertEquals("Sample Movie One", r.name)
        assertEquals(2021, r.year)
        assertEquals(listOf("Drama", "Short"), r.tags)
        assertEquals("${provider.mainUrl}/watch/movie-1.html", r.dataUrl)
    }

    @Test
    fun loadSeriesWithEpisodes() = runBlocking {
        val r = provider.load("${provider.mainUrl}/title/series-1.html") as TvSeriesLoadResponse
        assertEquals(3, r.episodes.size)
        assertEquals(listOf("Arrival", "Low tide", "Return"), r.episodes.map { it.name })
        assertEquals(listOf(1, 1, 2), r.episodes.map { it.season })
        assertEquals("${provider.mainUrl}/watch/series-1-s1e1.html", r.episodes[0].data)
    }

    @Test
    fun loadLinksGivesLinksAndSubtitles() = runBlocking {
        val links = ArrayList<ExtractorLink>()
        val subs = ArrayList<SubtitleFile>()
        val ok = provider.loadLinks("${provider.mainUrl}/watch/movie-1.html", false, { subs += it }, { links += it })
        assertTrue(ok)
        assertEquals(listOf(1080, 720), links.map { it.quality })
        assertEquals(ExtractorLinkType.M3U8, links[0].type)
        assertEquals("${provider.mainUrl}/", links[0].referer)
        assertEquals(listOf("English", "Japanese"), subs.map { it.lang })
        assertNotNull(subs[0].url)
    }
}
