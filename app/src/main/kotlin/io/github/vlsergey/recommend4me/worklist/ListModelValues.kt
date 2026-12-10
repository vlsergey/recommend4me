package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_MODEL
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey
import org.jooq.DSLContext

/**
 * THE VALUES THE MODELS GAVE THE ITEMS, AS THE INDEX OF THE LIST KEEPS THEM — the one place they are kept (user,
 * 2026-11-18): of an item, by the facet's key, its values beyond the site's own, in their order. Read of the connection
 * the caller gives: a task writing the index as written so far ([ListIndex.written]: what the filling of the values
 * compares the new with, what the rows of the search are made of); a screen as last committed ([ListIndex.searching]),
 * never waiting for the writing (2026-11-23: the page of the duplicates waited 2 minutes behind a task choosing its
 * works).
 */
object ListModelValues {
    /**
     * Of the items [ids] of the source [s]: item to facet to values, each a value of its facet's kind
     * ([io.github.vlsergey.recommend4me.value.ValueKinds]) — a row whose key is none left out —; an item of none, or of
     * no row, left out.
     */
    fun of(db: DSLContext, s: SourceStore, ids: Collection<Long>): Map<Long, Map<String, List<ValueKey>>> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, HashMap<String, MutableList<ValueKey>>>()
        val m = ITEM_MODEL
        ListAmong.of(db, ids.map { ItemKey(s.id, it).toString() }) {
            db.select(m.ITEM_KEY, m.FACET, m.VALUE_KEY)
                .from(m)
                .where(ListAmong.keyIn(m.ITEM_KEY))
                .orderBy(m.ITEM_KEY, m.FACET, m.POS)
                .fetch { r ->
                    val facet = r.value2()!!
                    val value = s.kinds.read(facet, r.value3()!!) ?: return@fetch
                    out.getOrPut(ItemKey.parse(r.value1()!!).id) { HashMap() }.getOrPut(facet) { ArrayList() } += value
                }
        }
        return out
    }
}
