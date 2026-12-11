package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.pairsOneOf
import io.github.vlsergey.recommend4me.item.ItemKey
import org.jooq.DSLContext
import org.jooq.Record5
import org.jooq.impl.DSL

/** THE NORMALIZED WORKS OF SEVERAL ITEMS, in the dictionaries: their items in the order the work is shown by them. */
class WorkGroups(private val db: DSLContext) {

    /**
     * Every normalized work of [sources] of several items, read whole by what [reads], with their items in the order
     * the work is shown by them: those with a value it is shown by first ([SITE_WORK.SHOWN_FIRST], a finished book's),
     * then the one that says the most of it ([SITE_WORK.FULLNESS]), those alike by their keys.
     *
     * The works of several items read first, by themselves, not as a subquery of the second read: H2 makes such a
     * subquery again for every row whenever anything was written to the database since it last made it — while the
     * background writes, a read of a second grew to one of a minute and more, and the extension's panel waited for it.
     */
    fun of(reads: WholeReads, sources: Collection<String>): Map<Long, List<ItemKey>> =
        itemsOfWorks(
            sources,
            reads
                .check("every work of several items")
                .let { _ -> db }
                .select(SITE_WORK.NORMALIZED)
                .from(SITE_WORK)
                .groupBy(SITE_WORK.NORMALIZED)
                .having(DSL.count().gt(1))
                .fetchSet { it.value1()!! },
        )

    /**
     * The works of several items of the items [keys] — of one work's page, a few — and their items, as [of] of all: by
     * the index of the items, two reads of a few rows, not a grouping of every binding of every site (2026-11-19: half
     * a second a reading of every work of several, twice a page of the extension).
     */
    fun of(sources: Collection<String>, keys: Collection<ItemKey>): Map<Long, List<ItemKey>> =
        itemsOfWorks(
            sources,
            keys.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
                db.select(SITE_WORK.NORMALIZED)
                    .from(SITE_WORK)
                    .where(pairsOneOf(SITE_WORK.SOURCE, SITE_WORK.ITEM, chunk.map { it.source to it.id }))
                    .fetch { it.value1()!! }
            },
        )

    /**
     * The items of the works [several] of the [sources], of those that have several, in the order they are shown by.
     */
    private fun itemsOfWorks(sources: Collection<String>, several: Set<Long>): Map<Long, List<ItemKey>> {
        if (several.isEmpty()) return emptyMap()
        // Their items by the index of the works, a thousand works a query: not every binding of every site read and
        // picked from — of a million and a half items, seconds a reading of every work of several (2026-11-18)
        return several
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(
                        SITE_WORK.NORMALIZED,
                        SITE_WORK.SOURCE,
                        SITE_WORK.ITEM,
                        SITE_WORK.SHOWN_FIRST,
                        SITE_WORK.FULLNESS,
                    )
                    .from(SITE_WORK)
                    .where(SITE_WORK.NORMALIZED.oneOf(chunk), SITE_WORK.SOURCE.oneOf(sources))
                    .fetch()
            }
            .sortedWith(SHOWN_ORDER)
            .groupBy({ it.value1()!! }, { ItemKey(it.value2()!!, it.value3()!!) })
            .filterValues { it.size > 1 }
    }

    private companion object {
        /** The items read by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000

        /**
         * The order a work is shown by its items, of the rows (work, source, item, shown first, fullness): shown first,
         * then the fullest, those alike by their keys; an item never measured last.
         */
        private val SHOWN_ORDER: Comparator<Record5<Long?, String?, Long?, Boolean?, Long?>> =
            compareBy<Record5<Long?, String?, Long?, Boolean?, Long?>, Boolean?>(nullsLast(reverseOrder())) {
                    it.value4()
                }
                .thenBy(nullsLast(reverseOrder())) { it.value5() }
                .thenBy { it.value2() }
                .thenBy { it.value3() }
    }
}
