// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource.model

/** A data class up to lib 16 and a plain class with the same members since; both link against this one. */
data class AnimesPage(val animes: List<SAnime>, val hasNextPage: Boolean)
