// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
@file:Suppress("PropertyName")

package eu.kanade.tachiyomi.animesource.model

import kotlinx.serialization.json.JsonObject
import java.io.Serializable

/** An episode: lib 14's fields, lib 16's filler mark, summary and preview, lib 17's memo. */
interface SEpisode : Serializable {

    var url: String

    var name: String

    var date_upload: Long

    var episode_number: Float

    var fillermark: Boolean

    var scanlator: String?

    var summary: String?

    var preview_url: String?

    /** Extra data the source keeps with the episode, not shown to users (lib 17). */
    var memo: JsonObject

    companion object {
        fun create(): SEpisode = SEpisodeImpl()
    }
}

class SEpisodeImpl : SEpisode {
    override lateinit var url: String
    override lateinit var name: String
    override var date_upload: Long = 0
    override var episode_number: Float = -1f
    override var fillermark: Boolean = false
    override var scanlator: String? = null
    override var summary: String? = null
    override var preview_url: String? = null
    override var memo: JsonObject = JsonObject(emptyMap())
}
