// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimeRelation
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SAnimeEpisodeUpdate
import eu.kanade.tachiyomi.animesource.model.SAnimeSeasonUpdate
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import rx.Observable

/**
 * An anime source. Every lib the host runs links against this one interface: lib 14 (details, episodes and videos
 * per episode, with RxJava forms), lib 16 (seasons, hosters and videos per hoster) and lib 17 (the combined
 * episode and season updates, related entries). What an extension's lib lacks answers
 * [UnsupportedOperationException].
 */
interface AnimeSource {

    /** Must be unique; [eu.kanade.tachiyomi.animesource.online.AnimeHttpSource] derives it from name, lang and version. */
    val id: Long

    val name: String

    val lang: String
        get() = ""

    val supportsLatest: Boolean

    fun getFilterList(): AnimeFilterList = AnimeFilterList()

    suspend fun getPopularAnime(page: Int): AnimesPage

    suspend fun getLatestUpdates(page: Int): AnimesPage

    suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage

    /** Lib 17: details, episodes or both; what was not asked for may come back as given. */
    suspend fun getAnimeEpisodeUpdate(
        anime: SAnime,
        episodes: List<SEpisode>,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
    ): SAnimeEpisodeUpdate

    /** Lib 17: details, seasons or both, for an entry whose fetch type is seasons. */
    suspend fun getAnimeSeasonUpdate(
        anime: SAnime,
        seasons: List<SAnime>,
        fetchDetails: Boolean,
        fetchSeasons: Boolean,
    ): SAnimeSeasonUpdate

    /** Lib 17. */
    val supportsRelatedAnime: Boolean
        get() = false

    /** Lib 17. */
    suspend fun getRelatedAnimeList(anime: SAnime): List<AnimeRelation> = emptyList()

    /** Lib 16: the hosters of an episode. */
    suspend fun getHosterList(episode: SEpisode): List<Hoster> = throw UnsupportedOperationException()

    /** Lib 16: the videos of a hoster. */
    suspend fun getVideoList(hoster: Hoster): List<Video> = throw UnsupportedOperationException()

    suspend fun getAnimeDetails(anime: SAnime): SAnime = throw UnsupportedOperationException()

    suspend fun getEpisodeList(anime: SAnime): List<SEpisode> = throw UnsupportedOperationException()

    /** Lib 16. */
    suspend fun getSeasonList(anime: SAnime): List<SAnime> = throw UnsupportedOperationException()

    /** Lib 14: the videos of an episode. */
    suspend fun getVideoList(episode: SEpisode): List<Video> = throw UnsupportedOperationException()

    @Deprecated("Use the suspend API instead", ReplaceWith("getAnimeDetails"))
    fun fetchAnimeDetails(anime: SAnime): Observable<SAnime> = throw UnsupportedOperationException()

    @Deprecated("Use the suspend API instead", ReplaceWith("getEpisodeList"))
    fun fetchEpisodeList(anime: SAnime): Observable<List<SEpisode>> = throw UnsupportedOperationException()

    @Deprecated("Use the suspend API instead", ReplaceWith("getVideoList"))
    fun fetchVideoList(episode: SEpisode): Observable<List<Video>> = throw UnsupportedOperationException()
}
