package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_DESCRIPTION
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_FACET
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.FacetValue
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ItemFacets::class.java)

/** THE VALUES THE SITE GIVES ITS ITEMS of every facet, in their order, as the source database holds them. */
interface ItemFacets {
    /** The values of the facet of the item written in place of those it had, each named in the dictionary. */
    fun setFacet(itemId: Long, facet: String, values: List<FacetValue>)

    /**
     * Removes the values, the names and the descriptions of every facet not among [facets]; how many values were
     * removed of each.
     */
    fun keepOnlyFacets(facets: Collection<String>): Map<String, Int>

    /** How many items have each value of a facet, as the site gives them: every value, read whole. */
    fun valueUses(reads: WholeReads, facet: String): Map<String, Int>

    /**
     * Whether any item has a value of the facet: one row of its index asked — of ficbook's kinds, not a count of 1.4
     * million values at every scoring of a facet ([valueUses]; 2026-11-19, half a second a page of the extension).
     */
    fun anyOf(facet: String): Boolean

    /** How many items have each of the [keys] of the facet: key to items, a key of none left out. */
    fun valueUsesOf(facet: String, keys: Collection<String>): Map<String, Int>

    /** The facets of one item: facet to keys in order ([facetsOf] of it alone). */
    fun facets(itemId: Long): Map<String, List<String>> = facetsOf(listOf(itemId))[itemId].orEmpty()

    /**
     * The facets of the items [ids]: item to facet to keys in order. By their ids, a batch of them ([ITEM_BATCH]) a
     * query, however many — never every value of the source read to pick from: a pass over every work reads them by
     * [forEachFacet], of what the queue gave.
     */
    fun facetsOf(ids: Collection<Long>): Map<Long, Map<String, List<String>>>

    /**
     * The items the site gives each of the [keys] of the facet: key to items. Of a facet of many values — the authors,
     * the fandoms, the tags —: one of one value ([io.github.vlsergey.recommend4me.source.FacetDef.single]) fails.
     */
    fun itemsWith(facet: String, keys: Collection<String>): Map<String, List<Long>>

    /**
     * A page of the values of the facet the items have, the most items first, then by the key — [limit] of them from
     * the [offset] —, each with how many items have it: chosen and counted in the database.
     */
    fun valuesByUses(facet: String, offset: Int, limit: Int): List<Pair<String, Int>>

    /**
     * Every item's keys of one facet, item by item, in no order of the site's: read whole. Of a facet of many values:
     * one of one value fails.
     */
    fun forEachFacet(reads: WholeReads, facet: String, action: (itemId: Long, keys: List<String>) -> Unit)
}

/**
 * The [ItemFacets] of the source database [db]: [changed] told of every item whose values were written, the values'
 * names written in the [dictionary]; a facet the site gives one value of at most in its column of the item's row
 * ([columns]), every other in the rows of the values; a facet the site does not keep read of what it keeps ([told]), by
 * an item's values alone.
 */
internal class ItemFacetRepository(
    private val db: DSLContext,
    private val changed: (Collection<Long>) -> Unit,
    private val dictionary: FacetDictionary,
    private val columns: ItemFacetColumns,
    private val told: ToldFacets,
) : ItemFacets {

    override fun setFacet(itemId: Long, facet: String, values: List<FacetValue>) {
        check(!told.has(facet)) { "the site does not keep the facet $facet: it is read of what it keeps" }
        val distinct = values.distinctBy { it.key }
        // The names first: whoever hears of the change reads the values by them (a site's fandom bound by its name)
        val named = distinct.filter { it.name != null }.associate { it.key to it.name!! }
        if (named.isNotEmpty()) dictionary.nameFacetValues(facet, named)
        if (columns.has(facet)) {
            if (columns.set(itemId, facet, distinct.map { it.key.take(VALUE_KEY_LENGTH) })) changed(listOf(itemId))
            return
        }
        // The key of every value and its name as the page wrote it (user, 2026-11-18: "ideally a work keeps both — the
        // tags and the names"): a value given with no name keeps the one it had
        val before =
            db.select(ITEM_FACET.VALUE_KEY, ITEM_FACET.NAME)
                .from(ITEM_FACET)
                .where(ITEM_FACET.ITEM_ID.eq(itemId), ITEM_FACET.FACET.eq(facet))
                .orderBy(ITEM_FACET.POSITION)
                .fetch { it.value1()!! to it.value2() }
        val was = before.toMap()
        val after = distinct.map { it.key to (it.name?.take(NAME_LENGTH) ?: was[it.key]) }
        if (before == after) return
        db.transaction { c ->
            val tx = DSL.using(c)
            tx.deleteFrom(ITEM_FACET).where(ITEM_FACET.ITEM_ID.eq(itemId), ITEM_FACET.FACET.eq(facet)).execute()
            after.forEachIndexed { i, (key, name) ->
                tx.insertInto(ITEM_FACET)
                    .set(ITEM_FACET.ITEM_ID, itemId)
                    .set(ITEM_FACET.FACET, facet)
                    .set(ITEM_FACET.VALUE_KEY, key.take(VALUE_KEY_LENGTH))
                    .set(ITEM_FACET.NAME, name)
                    .set(ITEM_FACET.POSITION, i)
                    .execute()
            }
        }
        // A name the site wrote anew is no change of the work: its values are the same
        if (before.map { it.first } != after.map { it.first }) changed(listOf(itemId))
    }

    override fun keepOnlyFacets(facets: Collection<String>): Map<String, Int> {
        val gone =
            db.select(ITEM_FACET.FACET)
                .from(ITEM_FACET)
                .where(ITEM_FACET.FACET.notIn(facets))
                .fetch(ITEM_FACET.FACET)
                .groupingBy { it!! }
                .eachCount()
        if (gone.isNotEmpty()) db.deleteFrom(ITEM_FACET).where(ITEM_FACET.FACET.notIn(facets)).execute()
        db.deleteFrom(FACET_VALUE).where(FACET_VALUE.FACET.notIn(facets)).execute()
        db.deleteFrom(FACET_VALUE_DESCRIPTION).where(FACET_VALUE_DESCRIPTION.FACET.notIn(facets)).execute()
        return gone
    }

    override fun valueUses(reads: WholeReads, facet: String): Map<String, Int> {
        reads.check("every value of the facet $facet")
        check(!told.has(facet)) { READ_BY_ITEMS + facet }
        if (columns.has(facet)) return columns.valuesByUses(facet, 0, Int.MAX_VALUE).toMap()
        return db.select(ITEM_FACET.VALUE_KEY, DSL.count())
            .from(ITEM_FACET)
            .where(ITEM_FACET.FACET.eq(facet))
            .groupBy(ITEM_FACET.VALUE_KEY)
            .fetchMap({ it.value1()!! }, { it.value2()!! })
    }

    override fun anyOf(facet: String): Boolean =
        when {
            // Of a facet told: any item of the facets it is told of — of one every work has alike, any item
            told.has(facet) ->
                told.from(facet).let { from -> if (from.isEmpty()) db.fetchExists(ITEM) else from.any(::anyOf) }
            columns.has(facet) -> columns.valuesByUses(facet, 0, 1).isNotEmpty()
            else -> db.fetchExists(ITEM_FACET, ITEM_FACET.FACET.eq(facet))
        }

    override fun valuesByUses(facet: String, offset: Int, limit: Int): List<Pair<String, Int>> {
        check(!told.has(facet)) { READ_BY_ITEMS + facet }
        if (columns.has(facet)) return columns.valuesByUses(facet, offset, limit)
        val uses = DSL.count()
        return db.select(ITEM_FACET.VALUE_KEY, uses)
            .from(ITEM_FACET)
            .where(ITEM_FACET.FACET.eq(facet))
            .groupBy(ITEM_FACET.VALUE_KEY)
            .orderBy(uses.desc(), ITEM_FACET.VALUE_KEY)
            .offset(offset)
            .limit(limit)
            .fetch { it.value1()!! to it.value2()!! }
    }

    override fun valueUsesOf(facet: String, keys: Collection<String>): Map<String, Int> =
        if (told.has(facet)) error(READ_BY_ITEMS + facet)
        else if (columns.has(facet)) columns.valueUsesOf(facet, keys)
        else
            keys
                .distinct()
                .chunked(ITEM_BATCH)
                .flatMap { chunk ->
                    db.select(ITEM_FACET.VALUE_KEY, DSL.count())
                        .from(ITEM_FACET)
                        .where(valuesOf(facet, chunk))
                        .groupBy(ITEM_FACET.VALUE_KEY)
                        .fetch { it.value1()!! to it.value2()!! }
                }
                .toMap()

    override fun facetsOf(ids: Collection<Long>): Map<Long, Map<String, List<String>>> {
        val asked = ids.toHashSet()
        // By their ids however many: never every value of the source read to pick from
        val out = HashMap<Long, Map<String, List<String>>>()
        asked.chunked(ITEM_BATCH).forEach { out.putAll(facetsByIds(it.toSet())) }
        // The facets of one value, of the items' rows
        columns.facetsOf(asked).forEach { (id, own) ->
            out[id] = out[id].orEmpty() + own.mapValues { listOf(it.value) }
        }
        // And those the site does not keep, read of what it keeps
        return asked.associateWith { told.with(out[it].orEmpty()) }.filterValues { it.isNotEmpty() }
    }

    /** The facets of the items [asked], by their ids in one query: item to facet to keys in order. */
    private fun facetsByIds(asked: Set<Long>): Map<Long, Map<String, List<String>>> {
        val out = HashMap<Long, MutableMap<String, MutableList<String>>>()
        db.select(ITEM_FACET.ITEM_ID, ITEM_FACET.FACET, ITEM_FACET.VALUE_KEY)
            .from(ITEM_FACET)
            .where(ITEM_FACET.ITEM_ID.`in`(asked))
            .orderBy(ITEM_FACET.ITEM_ID, ITEM_FACET.FACET, ITEM_FACET.POSITION)
            .fetch {
                out.getOrPut(it.value1()!!) { HashMap() }.getOrPut(it.value2()!!) { ArrayList() } += it.value3()!!
            }
        return out
    }

    override fun itemsWith(facet: String, keys: Collection<String>): Map<String, List<Long>> {
        check(!told.has(facet)) { READ_BY_ITEMS + facet }
        check(!columns.has(facet)) { "the items of a facet of one value are not read by its values: $facet" }
        if (keys.isEmpty()) return emptyMap()
        return keys
            .distinct()
            .chunked(ITEM_BATCH)
            .flatMap { chunk ->
                db.select(ITEM_FACET.VALUE_KEY, ITEM_FACET.ITEM_ID)
                    .from(ITEM_FACET)
                    .where(valuesOf(facet, chunk))
                    .fetch { it.value1()!! to it.value2()!! }
            }
            .groupBy({ it.first }, { it.second })
    }

    override fun forEachFacet(reads: WholeReads, facet: String, action: (itemId: Long, keys: List<String>) -> Unit) {
        reads.check("every value of every item of the facet $facet")
        check(!told.has(facet)) { READ_BY_ITEMS + facet }
        check(!columns.has(facet)) { "the items of a facet of one value are not read by its values: $facet" }
        // One pass of the facet's index, no order asked of the database: grouped by item here (user, 2026-11-18)
        val keys = HashMap<Long, MutableList<String>>()
        db.select(ITEM_FACET.ITEM_ID, ITEM_FACET.VALUE_KEY)
            .from(ITEM_FACET)
            .where(ITEM_FACET.FACET.eq(facet))
            .fetchSize(STREAMED_ROWS)
            .fetchLazy()
            .use { cursor ->
                cursor.forEach { keys.getOrPut(it.value1()!!) { ArrayList(1) } += it.value2()!! }
            }
        val progress = LoggedProgress(log, "the items of the facet $facet passed", keys.size.toLong())
        keys.forEach { (id, own) ->
            action(id, own)
            progress.advance()
        }
        progress.endedIfLong()
    }
}

/**
 * The rows of the values [keys] of the [facet], by the index of the facet and the value: a row of both a value, as
 * [io.github.vlsergey.recommend4me.database.SourceItems] — H2 takes `facet = ? AND value_key IN (…)` by the facet alone
 * and walks its every value, every author of every work of a site (2026-11-20: 22 s of a page of 30 authors).
 */
private fun valuesOf(facet: String, keys: Collection<String>): Condition =
    DSL.row(ITEM_FACET.FACET, ITEM_FACET.VALUE_KEY)
        .`in`(keys.map { DSL.row(DSL.`val`(facet, ITEM_FACET.FACET), DSL.`val`(it, ITEM_FACET.VALUE_KEY)) })

/** Why a facet the site does not keep is not read by its values: its values are read of an item's. */
private const val READ_BY_ITEMS = "the site does not keep the values of the facet, read of an item's own alone: "
