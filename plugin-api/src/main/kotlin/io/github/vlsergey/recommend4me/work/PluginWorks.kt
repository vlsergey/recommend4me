package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.item.ItemKey

/** A field of the works of a source a plugin names: its key, and whether its values are tags of the dictionary. */
class WorkField(val key: String, val tags: Boolean)

/**
 * THE WORKS AS A PLUGIN READS AND ANSWERS THEM, given by the application: the normalized work of a site's item, the
 * fields of its source and the names of their values, and an answer on a work's field written as the user's. What a
 * request of the plugin names and is not there is refused as the application refuses it (404, the key of its words).
 */
interface PluginWorks {
    /** The normalized work of the item [item]; refused of no such source or item. */
    fun workOf(item: ItemKey): Long

    /** The field [field] of the works of the [source]; refused of no such field. */
    fun field(source: String, field: String): WorkField

    /** The values [keys] of the field [field] of the [source] by the names they are shown by. */
    fun names(source: String, field: String, keys: Collection<String>): Map<String, String>

    /**
     * The [values] of the field [field] answered on the work of the item [item] as the user's answers are — those the
     * user answered on already left as they are: the user's word is never said again; the work's models told. Of a
     * field of tags, refused when one of them is no tag, nothing answered then.
     */
    fun answer(item: ItemKey, field: String, values: Collection<String>)
}
