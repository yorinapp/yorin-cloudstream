package app.yorin.cloudstream.stremio

import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.newTorrentLoadResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink

/** A fictional provider for the mapping tests. Everything it returns is made up. */
class FakeApi(
    override var name: String = "Fake Site",
    override var mainUrl: String = "https://fake.test",
) : MainAPI() {
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val mainPage = mainPageOf("/new" to "New", "/popular" to "Popular")

    val mainPageCalls = mutableListOf<Pair<String, Int>>()
    val searchCalls = mutableListOf<Pair<String, Int>>()
    var loadCalls = 0
    var linkCalls = 0

    /** Each page has 2 movies and 1 series. */
    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        mainPageCalls += request.name to page
        val items = listOf(
            newMovieSearchResponse("${request.name} movie ${page}a", "$mainUrl/movie/${request.name}-$page-a", TvType.Movie) {
                posterUrl = "$mainUrl/p/$page.jpg"
            },
            newMovieSearchResponse("${request.name} movie ${page}b", "$mainUrl/movie/${request.name}-$page-b", TvType.Movie),
            newTvSeriesSearchResponse("${request.name} series $page", "$mainUrl/series/${request.name}-$page", TvType.TvSeries),
        )
        return newHomePageResponse(request.name, items, hasNext = page < 3)
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        searchCalls += query to page
        return newSearchResponseList(
            listOf(newMovieSearchResponse("Found $query $page", "$mainUrl/movie/found-$page", TvType.Movie)),
            hasNext = page < 2,
        )
    }

    override suspend fun load(url: String): LoadResponse? {
        loadCalls++
        return when {
            url.contains("/series/") -> newTvSeriesLoadResponse(
                "The Series", url, TvType.TvSeries,
                listOf(
                    newEpisode("$mainUrl/ep/1") { name = "Pilot"; season = 1; episode = 1; date = 1_700_000_000_000L; description = "First" },
                    newEpisode("$mainUrl/ep/2") { name = "Second"; season = 1; episode = 2 },
                    newEpisode("$mainUrl/ep/3") { season = 2 },
                ),
            ) {
                plot = "A plot"
                year = 2020
                tags = listOf("Drama")
                posterUrl = "$mainUrl/poster.jpg"
                backgroundPosterUrl = "$mainUrl/bg.jpg"
            }
            url.contains("/torrent/") -> newTorrentLoadResponse(
                "A Torrent", url,
                magnet = "magnet:?xt=urn:btih:ABCDEF0123456789&dn=x&tr=udp%3A%2F%2Ftracker.test%3A80",
            )
            url.contains("/missing") -> null
            else -> newMovieLoadResponse("The Movie", url, TvType.Movie, "$mainUrl/watch/${url.substringAfterLast('/')}") {
                plot = "Movie plot"
                year = 1999
                duration = 98
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        linkCalls++
        if (data.contains("/fail")) throw IllegalStateException("site is down")
        if (data.contains("/nothing")) return false
        callback(newExtractorLink("Fake Host", "Fake Host", "$mainUrl/video/1080.m3u8", ExtractorLinkType.M3U8) {
            quality = 1080
            referer = "$mainUrl/"
            headers = mapOf("User-Agent" to "TestAgent")
        })
        callback(newExtractorLink("Fake Host", "Fake Host", "$mainUrl/video/480.mp4", ExtractorLinkType.VIDEO) {
            quality = 480
        })
        callback(newExtractorLink("Fake Host", "Fake Host", "$mainUrl/video/480.mp4", ExtractorLinkType.VIDEO) {
            quality = 480
        })
        subtitleCallback(newSubtitleFile("English", "$mainUrl/sub/en.vtt"))
        subtitleCallback(newSubtitleFile("pt", "$mainUrl/sub/pt.vtt"))
        return true
    }
}
