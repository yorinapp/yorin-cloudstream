package app.yorin.extensionhost

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * An Aniyomi source's AnimeFilterList in the JSON form of [FilterJson] (`anime.filters`, and back in `anime.search`):
 * Aniyomi's filters are Mihon's under other class names, so apps handle both the same way.
 */
object AnimeFilterJson {

    fun encode(filters: List<AnimeFilter<*>>): JsonArray = buildJsonArray {
        filters.forEach { add(encode(it)) }
    }

    fun encode(filter: AnimeFilter<*>): JsonObject = buildJsonObject {
        put("type", typeOf(filter))
        put("name", filter.name)
        when (filter) {
            is AnimeFilter.Header, is AnimeFilter.Separator -> Unit
            is AnimeFilter.Text -> put("state", filter.state)
            is AnimeFilter.CheckBox -> put("state", filter.state)
            is AnimeFilter.TriState -> put("state", filter.state)
            is AnimeFilter.Select<*> -> {
                put("values", JsonArray(filter.values.map { JsonPrimitive(it.toString()) }))
                put("state", filter.state)
            }
            is AnimeFilter.Sort -> {
                put("values", JsonArray(filter.values.map(::JsonPrimitive)))
                val selection = filter.state
                put(
                    "state",
                    if (selection == null) {
                        JsonNull
                    } else {
                        buildJsonObject {
                            put("index", selection.index)
                            put("ascending", selection.ascending)
                        }
                    },
                )
            }
            is AnimeFilter.Group<*> -> put("state", encode(filter.state.filterIsInstance<AnimeFilter<*>>()))
        }
    }

    /** Sets the states in [state] on [filters], by position; entries that don't fit are skipped. */
    fun apply(filters: List<AnimeFilter<*>>, state: JsonArray) {
        filters.zip(state).forEach { (filter, entry) ->
            val obj = entry as? JsonObject ?: return@forEach
            if ((obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content != typeOf(filter)) return@forEach
            if ("state" !in obj) return@forEach
            apply(filter, obj["state"]!!)
        }
    }

    private fun apply(filter: AnimeFilter<*>, value: JsonElement) {
        when (filter) {
            is AnimeFilter.Header, is AnimeFilter.Separator -> Unit
            is AnimeFilter.Text -> value.string()?.let { filter.state = it }
            is AnimeFilter.CheckBox -> value.boolean()?.let { filter.state = it }
            is AnimeFilter.TriState -> value.int()?.takeIf { it in 0..2 }?.let { filter.state = it }
            is AnimeFilter.Select<*> -> value.int()?.takeIf { it in filter.values.indices }?.let { filter.state = it }
            is AnimeFilter.Sort -> when (value) {
                JsonNull -> filter.state = null
                is JsonObject -> {
                    val index = value["index"]?.int()?.takeIf { it in filter.values.indices }
                    val ascending = value["ascending"]?.boolean()
                    if (index != null && ascending != null) filter.state = AnimeFilter.Sort.Selection(index, ascending)
                }
                else -> Unit
            }
            is AnimeFilter.Group<*> -> (value as? JsonArray)?.let { apply(filter.state.filterIsInstance<AnimeFilter<*>>(), it) }
        }
    }

    private fun typeOf(filter: AnimeFilter<*>): String = when (filter) {
        is AnimeFilter.Header -> "header"
        is AnimeFilter.Separator -> "separator"
        is AnimeFilter.Text -> "text"
        is AnimeFilter.CheckBox -> "checkbox"
        is AnimeFilter.TriState -> "tristate"
        is AnimeFilter.Select<*> -> "select"
        is AnimeFilter.Sort -> "sort"
        is AnimeFilter.Group<*> -> "group"
    }

    private fun JsonElement.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonElement.boolean(): Boolean? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

    private fun JsonElement.int(): Int? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
}
