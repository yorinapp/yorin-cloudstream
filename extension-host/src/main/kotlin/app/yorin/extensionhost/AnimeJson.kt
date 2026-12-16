package app.yorin.extensionhost

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Headers

/**
 * The JSON forms of Aniyomi's models in the host's answers, beside the manga ones in [ExtensionHost]:
 * - a source: `{id, name, lang, supportsLatest, pkgName, family: "anime", configurable, baseUrl?, versionId?}`;
 * - an anime: `{url, title, artist, author, description, genre, status, thumbnailUrl, backgroundUrl,
 *   updateStrategy, fetchType, seasonNumber, initialized, memo?}` (taken back by `anime.details` and
 *   `anime.episodes`, url required);
 * - an episode: `{url, name, dateUpload, episodeNumber, scanlator, fillermark, summary, previewUrl, memo?}`;
 * - a video: `{url, quality, pageUrl?, headers: {name: value}, subtitles: [{url, lang}], audio: [{url, lang}],
 *   resolution?, bitrate?, preferred, hoster?}`, `url` being the stream and `quality` its title; a video without
 *   headers gets its source's (User-Agent, Referer, ...), which Aniyomi's player sends for it.
 */
internal object AnimeJson {

    fun source(source: AnimeSource, pkgName: String) = buildJsonObject {
        put("id", source.id.toString())
        put("name", source.name)
        put("lang", source.lang)
        put("supportsLatest", source.supportsLatest)
        put("pkgName", pkgName)
        put("family", ExtensionFamily.ANIME.code)
        put("configurable", source is ConfigurableAnimeSource)
        if (source is AnimeHttpSource) {
            put("baseUrl", runCatching { source.baseUrl }.getOrNull())
            put("versionId", source.versionId)
        }
    }

    fun anime(anime: SAnime, fallback: SAnime?) = buildJsonObject {
        // A details answer may leave url and title unset (Aniyomi keeps its own).
        put("url", runCatching { anime.url }.getOrNull() ?: fallback?.url)
        put("title", runCatching { anime.title }.getOrNull() ?: fallback?.title)
        put("artist", anime.artist)
        put("author", anime.author)
        put("description", anime.description)
        put("genre", anime.genre)
        put("status", anime.status)
        put("thumbnailUrl", anime.thumbnail_url)
        put("backgroundUrl", anime.background_url)
        put("updateStrategy", anime.update_strategy.name)
        put("fetchType", anime.fetch_type.name)
        put("seasonNumber", anime.season_number)
        put("initialized", anime.initialized)
        if (anime.memo.isNotEmpty()) put("memo", anime.memo)
    }

    fun animeFrom(o: JsonObject): SAnime = SAnime.create().apply {
        url = o.string("url")
        title = o.stringOrNull("title").orEmpty()
        artist = o.stringOrNull("artist")
        author = o.stringOrNull("author")
        description = o.stringOrNull("description")
        genre = o.stringOrNull("genre")
        status = (o["status"] as? JsonPrimitive)?.content?.toIntOrNull() ?: SAnime.UNKNOWN
        thumbnail_url = o.stringOrNull("thumbnailUrl")
        background_url = o.stringOrNull("backgroundUrl")
        update_strategy = o.stringOrNull("updateStrategy")?.let { s -> AnimeUpdateStrategy.entries.firstOrNull { it.name == s } }
            ?: AnimeUpdateStrategy.ALWAYS_UPDATE
        fetch_type = o.stringOrNull("fetchType")?.let { s -> FetchType.entries.firstOrNull { it.name == s } } ?: FetchType.Episodes
        season_number = (o["seasonNumber"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: -1.0
        initialized = (o["initialized"] as? JsonPrimitive)?.content == "true"
        (o["memo"] as? JsonObject)?.let { memo = it }
    }

    fun episode(episode: SEpisode) = buildJsonObject {
        put("url", episode.url)
        put("name", episode.name)
        put("dateUpload", episode.date_upload)
        put("episodeNumber", episode.episode_number)
        put("scanlator", episode.scanlator)
        put("fillermark", episode.fillermark)
        put("summary", episode.summary)
        put("previewUrl", episode.preview_url)
        if (episode.memo.isNotEmpty()) put("memo", episode.memo)
    }

    fun episodeFrom(o: JsonObject): SEpisode = SEpisode.create().apply {
        url = o.string("url")
        name = o.stringOrNull("name").orEmpty()
        date_upload = (o["dateUpload"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        episode_number = (o["episodeNumber"] as? JsonPrimitive)?.content?.toFloatOrNull() ?: -1f
        scanlator = o.stringOrNull("scanlator")
        fillermark = (o["fillermark"] as? JsonPrimitive)?.content == "true"
        summary = o.stringOrNull("summary")
        preview_url = o.stringOrNull("previewUrl")
        (o["memo"] as? JsonObject)?.let { memo = it }
    }

    /** [fallbackHeaders] (the source's) stand in for a video that has none. */
    fun video(video: Video, hoster: Hoster?, fallbackHeaders: Headers?) = buildJsonObject {
        put("url", video.videoUrl)
        put("quality", video.videoTitle)
        video.url.takeIf { it.isNotBlank() }?.let { put("pageUrl", it) }
        put("headers", buildJsonObject { (video.headers ?: fallbackHeaders)?.forEach { (name, value) -> put(name, value) } })
        put("subtitles", tracks(video.subtitleTracks))
        put("audio", tracks(video.audioTracks))
        video.resolution?.let { put("resolution", it) }
        video.bitrate?.let { put("bitrate", it) }
        put("preferred", video.preferred)
        hoster?.let { put("hoster", it.hosterName) }
    }

    private fun tracks(tracks: List<Track>) = JsonArray(
        tracks.map { t ->
            buildJsonObject {
                put("url", t.url)
                put("lang", t.lang)
            }
        },
    )
}
