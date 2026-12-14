package com.example.cs3

import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.fixUrl
import com.lagradost.cloudstream3.fixUrlNull
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.jsoup.nodes.Element

/**
 * A provider for a fictional site whose pages are in `example-extension/site/`: static HTML with
 * `.card` items, a title page per item and a watch page with `<source>` and `<track>` tags.
 */
class ExampleProvider : MainAPI() {
    override var name = "Example Site"
    override var mainUrl = "http://127.0.0.1:8099"
    override var lang = "en"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "/index" to "Latest movies",
        "/series" to "Series",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val suffix = if (page > 1) "-$page" else ""
        val doc = app.get("$mainUrl${request.data}$suffix.html").document
        val items = doc.select(".card").mapNotNull { toSearchResult(it) }
        return newHomePageResponse(request.name, items, hasNext = page < 2 && request.data == "/index")
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        val doc = app.get("$mainUrl/search.html?q=$query").document
        val items = doc.select(".card")
            .filter { it.selectFirst(".title")?.text()?.contains(query, ignoreCase = true) == true }
            .mapNotNull { toSearchResult(it) }
        return newSearchResponseList(items, hasNext = false)
    }

    private fun toSearchResult(card: Element): SearchResponse? {
        val link = card.selectFirst("a") ?: return null
        val title = card.selectFirst(".title")?.text() ?: return null
        val href = link.attr("href")
        val poster = fixUrlNull(card.selectFirst("img")?.attr("src"))
        return if (card.hasClass("series")) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) { this.posterUrl = poster }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) { this.posterUrl = poster }
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document
        val title = doc.selectFirst("h1")?.text() ?: return null
        val poster = doc.selectFirst("img.poster")?.attr("src")
        val plot = doc.selectFirst(".plot")?.text()
        val year = doc.selectFirst(".year")?.text()?.toIntOrNull()
        val tags = doc.select(".tag").map { it.text() }

        val episodes = doc.select("li.ep")
        return if (episodes.isEmpty()) {
            newMovieLoadResponse(title, url, TvType.Movie, fixUrl(doc.selectFirst("[data-watch]")?.attr("data-watch") ?: return null)) {
                this.posterUrl = poster
                this.plot = plot
                this.year = year
                this.tags = tags
            }
        } else {
            val list = episodes.map {
                newEpisode(url = it.attr("data-watch"), initializer = {
                    this.name = it.text()
                    this.season = it.attr("data-season").toIntOrNull()
                    this.episode = it.attr("data-episode").toIntOrNull()
                })
            }
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, list) {
                this.posterUrl = poster
                this.plot = plot
                this.year = year
                this.tags = tags
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        val doc = app.get(data).document
        var found = false
        doc.select("source").forEach { source ->
            val src = source.attr("src")
            val label = source.attr("label")
            callback(
                newExtractorLink(name, "$name $label", src, ExtractorLinkType.M3U8) {
                    this.referer = "$mainUrl/"
                    this.quality = label.removeSuffix("p").toIntOrNull() ?: 0
                }
            )
            found = true
        }
        doc.select("track").forEach { track ->
            subtitleCallback(newSubtitleFile(track.attr("label"), track.attr("src")))
        }
        return found
    }
}
