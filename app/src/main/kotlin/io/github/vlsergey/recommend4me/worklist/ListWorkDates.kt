package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant

/**
 * WHEN THE DATA THE STAGES MAKE OF THE ITEMS LAST CHANGED, as the index of the list keeps it ([WorkDatum.column]): of
 * the items asked by their keys, the latest of the [WorkDatum]s asked — the vectors of their texts, the windows of
 * their chapters —. What a stage made is dated here alone: the source's database dates the site's data.
 */
object ListWorkDates {

    /** Of the items [ids] of the [source], the latest date of the [datums]; an item of none dated left out. */
    fun of(index: ListIndex, source: String, ids: Collection<Long>, datums: Collection<WorkDatum>): Map<Long, Instant> {
        if (ids.isEmpty() || datums.isEmpty()) return emptyMap()
        val columns = datums.map { it.column }
        val out = HashMap<Long, Instant>()
        index.searching { db ->
            ListAmong.of(db, ids.map { ItemKey(source, it).toString() }) {
                db.select(listOf(ITEM.ITEM_KEY) + columns).from(ITEM).where(ListAmong.keyIn(ITEM.ITEM_KEY)).fetch { r ->
                    columns
                        .mapNotNull { r.get(it) }
                        .maxOrNull()
                        ?.let { out[ItemKey.parse(r.get(ITEM.ITEM_KEY)!!).id] = it }
                }
            }
        }
        return out
    }
}
