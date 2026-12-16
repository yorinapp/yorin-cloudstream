// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource.online

import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * A source over a website parsed with Jsoup selectors. The lists, details and episodes are in every lib; lib 14's
 * videos (`videoListSelector`, `videoFromElement`, `videoUrlParse(document)`) and lib 16's seasons
 * (`seasonListSelector`, `seasonFromElement`) answer [UnsupportedOperationException] unless the extension has them.
 */
@Suppress("DEPRECATION")
abstract class ParsedAnimeHttpSource : AnimeHttpSource() {

    override fun popularAnimeParse(response: Response): AnimesPage =
        page(response, popularAnimeSelector(), popularAnimeNextPageSelector(), ::popularAnimeFromElement)

    protected abstract fun popularAnimeSelector(): String

    protected abstract fun popularAnimeFromElement(element: Element): SAnime

    protected abstract fun popularAnimeNextPageSelector(): String?

    override fun searchAnimeParse(response: Response): AnimesPage =
        page(response, searchAnimeSelector(), searchAnimeNextPageSelector(), ::searchAnimeFromElement)

    protected abstract fun searchAnimeSelector(): String

    protected abstract fun searchAnimeFromElement(element: Element): SAnime

    protected abstract fun searchAnimeNextPageSelector(): String?

    override fun latestUpdatesParse(response: Response): AnimesPage =
        page(response, latestUpdatesSelector(), latestUpdatesNextPageSelector(), ::latestUpdatesFromElement)

    protected abstract fun latestUpdatesSelector(): String

    protected abstract fun latestUpdatesFromElement(element: Element): SAnime

    protected abstract fun latestUpdatesNextPageSelector(): String?

    private fun page(response: Response, selector: String, next: String?, item: (Element) -> SAnime): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select(selector).map(item)
        val hasNextPage = next?.let { document.selectFirst(it) } != null
        return AnimesPage(animes, hasNextPage)
    }

    override fun animeDetailsParse(response: Response): SAnime = animeDetailsParse(response.asJsoup())

    protected abstract fun animeDetailsParse(document: Document): SAnime

    override fun episodeListParse(response: Response): List<SEpisode> =
        response.asJsoup().select(episodeListSelector()).map { episodeFromElement(it) }

    protected abstract fun episodeListSelector(): String

    protected abstract fun episodeFromElement(element: Element): SEpisode

    override fun seasonListParse(response: Response): List<SAnime> =
        response.asJsoup().select(seasonListSelector()).map { seasonFromElement(it) }

    /** Lib 16. */
    protected open fun seasonListSelector(): String = throw UnsupportedOperationException()

    /** Lib 16. */
    protected open fun seasonFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun videoListParse(response: Response): List<Video> =
        response.asJsoup().select(videoListSelector()).map { videoFromElement(it) }

    /** Lib 14. */
    protected open fun videoListSelector(): String = throw UnsupportedOperationException()

    /** Lib 14. */
    protected open fun videoFromElement(element: Element): Video = throw UnsupportedOperationException()

    override fun videoUrlParse(response: Response): String = videoUrlParse(response.asJsoup())

    /** Lib 14. */
    protected open fun videoUrlParse(document: Document): String = throw UnsupportedOperationException()
}
