// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource

/** Creates several sources at run time (languages, mirrors); named in the manifest instead of a source class. */
interface AnimeSourceFactory {
    fun createSources(): List<AnimeSource>
}
