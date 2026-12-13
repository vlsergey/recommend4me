package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_FACET
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** THE KEY OF A VALUE OF THE ITEMS GIVEN ANOTHER: one value of the site known by two keys made one ([NamedValues]). */
interface ItemValueKeys {
    /**
     * Every value of the facet among the keys of [keys] made the value it maps to on every item that has it, in its
     * place and with the name the item gave it; an item that has the new one already loses the old. All of them in one
     * transaction, the items changed told as written once: every listener of the writing reads its works once a
     * portion, not once a value. Of a facet of many values, given by names
     * ([io.github.vlsergey.recommend4me.source.FacetDef.byName]): one of one value fails.
     */
    fun rekey(facet: String, keys: Map<String, String>): List<Long>

    /**
     * The [keys] of the facet some item has: one lookup a key by the index of the values — H2 matches a list bound to
     * the query against every row of the facet, 5 s of ficbook's authors (2026-11-20).
     */
    fun given(facet: String, keys: Collection<String>): List<String>
}

/**
 * The [ItemValueKeys] of the source database [db]: [changed] told of every item whose values were keyed anew; a facet
 * of one value in its column of the item's row ([columns]).
 */
internal class ItemValueKeyRepository(
    private val db: DSLContext,
    private val changed: (Collection<Long>) -> Unit,
    private val columns: ItemFacetColumns,
) : ItemValueKeys {

    override fun rekey(facet: String, keys: Map<String, String>): List<Long> {
        check(!columns.has(facet)) { "a facet of one value is of no values known by two keys: $facet" }
        val f = ITEM_FACET
        val items =
            keys.keys
                .flatMap { from ->
                    db.select(f.ITEM_ID).from(f).where(f.FACET.eq(facet), f.VALUE_KEY.eq(from)).fetch(f.ITEM_ID)
                }
                .filterNotNull()
                .distinct()
        if (items.isEmpty()) return items
        db.transaction { c ->
            val tx = DSL.using(c)
            val other = f.`as`("other")
            keys.forEach { (from, to) ->
                val key = to.take(VALUE_KEY_LENGTH)
                tx.deleteFrom(f)
                    .where(f.FACET.eq(facet), f.VALUE_KEY.eq(from))
                    .andExists(
                        DSL.selectOne()
                            .from(other)
                            .where(other.ITEM_ID.eq(f.ITEM_ID), other.FACET.eq(facet), other.VALUE_KEY.eq(key))
                    )
                    .execute()
                tx.update(f).set(f.VALUE_KEY, key).where(f.FACET.eq(facet), f.VALUE_KEY.eq(from)).execute()
            }
        }
        changed(items)
        return items
    }

    override fun given(facet: String, keys: Collection<String>): List<String> =
        if (columns.has(facet)) columns.valueUsesOf(facet, keys).keys.toList()
        else
            keys.distinct().filter {
                db.fetchExists(ITEM_FACET, ITEM_FACET.FACET.eq(facet), ITEM_FACET.VALUE_KEY.eq(it))
            }
}
