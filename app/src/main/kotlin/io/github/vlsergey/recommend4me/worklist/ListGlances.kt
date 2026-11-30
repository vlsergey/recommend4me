package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_NUMBER
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant

/**
 * What the index of the list holds of an item for its card at a glance: its title as the user corrected it, when it was
 * updated, the prediction of its work and its chance of interest, its numbers by their ids ([ListRows]) — read before
 * any database of a site (owner, 2026-11-30: "first show what is in the card, then load what is needed of the main
 * database").
 */
class ListGlance(
    val title: String,
    val updated: Instant,
    val prediction: Double?,
    val interest: Double?,
    val numbers: Map<String, Double>,
)

/** The glances of items by their keys, of the index of the list alone. */
object ListGlances {

    /** Of the items [keys], every one's glance; an item the index does not hold left out. */
    fun of(index: ListIndex, keys: Collection<ItemKey>): Map<ItemKey, ListGlance> {
        if (keys.isEmpty()) return emptyMap()
        return index.searching { db ->
            ListAmong.of(db, keys.map { it.toString() }) {
                val numbers = HashMap<ItemKey, MutableMap<String, Double>>()
                db.select(ITEM_NUMBER.ITEM_KEY, ITEM_NUMBER.NUMBER_ID, ITEM_NUMBER.CONTENT)
                    .from(ITEM_NUMBER)
                    .where(ListAmong.keyIn(ITEM_NUMBER.ITEM_KEY))
                    .fetch { r ->
                        numbers.getOrPut(ItemKey.parse(r.value1()!!)) { HashMap() }[r.value2()!!] = r.value3()!!
                    }
                db.select(ITEM.ITEM_KEY, ITEM.TITLE, ITEM.UPDATED, ITEM.PREDICTION, ITEM.MODEL_INTEREST)
                    .from(ITEM)
                    .where(ListIndex.AMONG)
                    .fetch { r ->
                        val key = ItemKey.parse(r.value1()!!)
                        key to
                            ListGlance(
                                r.value2()!!,
                                Instant.ofEpochMilli(r.value3()!!),
                                r.value4(),
                                r.value5(),
                                numbers[key].orEmpty(),
                            )
                    }
                    .toMap()
            }
        }
    }
}
