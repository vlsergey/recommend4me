package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_NUMBER
import org.jooq.DSLContext

/** THE NUMBERS THE SITE GIVES ITS ITEMS — by their keys, as the source database holds them. */
interface ItemNumbers {
    /** The numbers of the item written; a null or a NaN one removed. */
    fun setNumbers(itemId: Long, numbers: Map<String, Double?>)

    /** The numbers of one item: key to value. */
    fun numbers(itemId: Long): Map<String, Double>

    /** The numbers of the items [ids]: item to key to value. */
    fun numbersOf(ids: Collection<Long>): Map<Long, Map<String, Double>>
}

/**
 * The [ItemNumbers] of the source database [db]; [changed] told of an item whose numbers the site tells anew, as its
 * facets and texts are: the index of the list writes it anew by its date ([ItemChanges]).
 */
internal class ItemNumberRepository(private val db: DSLContext, private val changed: (Collection<Long>) -> Unit) :
    ItemNumbers {

    override fun setNumbers(itemId: Long, numbers: Map<String, Double?>) {
        val before = numbers(itemId)
        numbers.forEach { (key, value) ->
            if (value == null || value.isNaN()) {
                db.deleteFrom(ITEM_NUMBER)
                    .where(ITEM_NUMBER.ITEM_ID.eq(itemId), ITEM_NUMBER.NUMBER_KEY.eq(key))
                    .execute()
            } else {
                db.insertInto(ITEM_NUMBER)
                    .set(ITEM_NUMBER.ITEM_ID, itemId)
                    .set(ITEM_NUMBER.NUMBER_KEY, key)
                    .set(ITEM_NUMBER.CONTENT, value)
                    .onDuplicateKeyUpdate()
                    .set(ITEM_NUMBER.CONTENT, value)
                    .execute()
            }
        }
        if (numbers.any { (key, value) -> before[key] != value?.takeUnless { it.isNaN() } }) changed(listOf(itemId))
    }

    override fun numbers(itemId: Long): Map<String, Double> =
        db.select(ITEM_NUMBER.NUMBER_KEY, ITEM_NUMBER.CONTENT)
            .from(ITEM_NUMBER)
            .where(ITEM_NUMBER.ITEM_ID.eq(itemId))
            .fetch()
            .associate { it.value1()!! to it.value2()!! }

    override fun numbersOf(ids: Collection<Long>): Map<Long, Map<String, Double>> {
        val out = HashMap<Long, MutableMap<String, Double>>()
        ids.distinct().chunked(ITEM_BATCH).forEach { chunk ->
            db.select(ITEM_NUMBER.ITEM_ID, ITEM_NUMBER.NUMBER_KEY, ITEM_NUMBER.CONTENT)
                .from(ITEM_NUMBER)
                .where(ITEM_NUMBER.ITEM_ID.oneOf(chunk))
                .fetch { out.getOrPut(it.value1()!!) { HashMap() }[it.value2()!!] = it.value3()!! }
        }
        return out
    }
}
