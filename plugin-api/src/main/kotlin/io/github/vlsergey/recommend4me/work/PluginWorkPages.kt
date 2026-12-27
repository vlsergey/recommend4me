package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.item.ItemKey

/** The same bounded pages and fields a reader sees, for plugins that work with the text of a work. */
interface PluginWorkPages {
    fun books(rated: Boolean, order: BookOrder, offset: Int, limit: Int): BookPage

    /** Current editions of a page of normalized works. Only items of installed sources can be opened. */
    fun editionsOf(works: Collection<Long>): Map<Long, List<ItemKey>>

    fun edition(item: ItemKey): WorkEdition

    fun chapter(item: ItemKey, part: String): String

    fun field(item: ItemKey, facet: String): ReadingField

    fun lookup(source: String, facet: String, query: String, limit: Int): List<ReadingChoice>

    /** Mark all the answers given on this field. An agent can never replace an owner's mark. */
    fun complete(item: ItemKey, facet: String, saidBy: String)
}

enum class BookOrder {
    SCORE,
    GRADE,
    INTEREST,
}

class BookPage(val books: List<RankedBook>, val nextOffset: Int?)

class RankedBook(val item: ItemKey, val title: String, val work: String)

class WorkEdition(
    val title: String,
    val sites: List<ItemKey>,
    val synopsis: List<String>,
    val parts: List<ReadingPart>,
    val series: List<SeriesBook>,
)

class SeriesBook(val item: ItemKey, val title: String, val positions: Map<String, Int>)

class ReadingPart(val id: String, val title: String?, val available: Boolean)

class ReadingField(
    val complete: Boolean,
    val saidBy: String?,
    val words: Map<String, List<String>>,
    val values: List<ReadingValue>,
)

class ReadingValue(
    val key: String,
    val name: String,
    val group: String?,
    val fromSite: Boolean,
    val corrected: String?,
    val saidBy: String?,
    val implied: Boolean,
    val impliedByAnswer: Boolean,
    val chance: Double?,
)

class ReadingChoice(
    val key: String,
    val name: String,
    val group: String?,
    val universes: List<String>,
    val parents: List<String>,
    val ignored: Boolean,
)
