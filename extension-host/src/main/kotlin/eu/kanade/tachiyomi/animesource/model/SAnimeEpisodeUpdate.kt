// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource.model

/** What [eu.kanade.tachiyomi.animesource.AnimeSource.getAnimeEpisodeUpdate] answers (lib 17). */
class SAnimeEpisodeUpdate(val anime: SAnime, val episodes: List<SEpisode>)
