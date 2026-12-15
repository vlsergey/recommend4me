package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.correction.TypeLinkRepository.Companion.DIFFERENT
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import java.time.Instant

/**
 * THE NORMALIZED WORKS OF THE ITEMS OF ONE CONTENT TYPE: of its [sources], the works of items and the items of works.
 */
class TypeWorks(private val works: WorkRepository, private val sources: Collection<String>) {

    /** The [datum] of the works of the [items] changed by the user's word [at] ([WorkChanges]). */
    fun changed(items: Collection<ItemKey>, datum: WorkDatum, at: Instant) = works.changes.changed(items, datum, at)

    /**
     * Of the items [ids] of the [source], the date every kind of the user's word on its work last changed
     * ([WorkChanges.ofItems]), milliseconds.
     */
    fun datesOf(source: String, ids: Collection<Long>): Map<Long, Map<WorkDatum, Long>> =
        works.changes.ofItems(source, ids)

    /** The [datum] of the normalized [works] changed [at] ([WorkChanges]). */
    fun worksChanged(works: Collection<Long>, datum: WorkDatum, at: Instant) =
        this.works.changes.worksChanged(works, datum, at)

    /**
     * The next [limit] works of the type whose items wait to be asked to be written to the index of the list anew, the
     * one waiting longest first ([WorkChanges.waiting]).
     */
    fun waiting(limit: Int): List<Long> = works.changes.waiting(sources, limit)

    /** The documents of the items of the [works] asked to be written anew, of what the works were [at]. */
    fun listed(works: Collection<Long>, at: Instant) = this.works.changes.listed(works, at)

    /** The item [key] removed from the library: of no work. */
    fun forget(key: ItemKey) = works.membership.forget(key)

    /** The items of the [works] among the type's sources: work to its items. */
    fun itemsOf(works: Collection<Long>): Map<Long, List<ItemKey>> = this.works.itemsOf(works, sources)

    /** The two works of every pair of the [among] the user said to be different works, the smaller id first. */
    fun differentWorks(among: Collection<Long>): List<Pair<Long, Long>> = works.relations.saidOf(among, DIFFERENT)

    /** The normalized works of the [items]: item to work, of those bound to one. */
    fun worksOf(items: Collection<ItemKey>): Map<ItemKey, Long> =
        items
            .groupBy { it.source }
            .flatMap { (source, keys) ->
                works.ofItems(source, keys.map { it.id }).map { (id, work) -> ItemKey(source, id) to work }
            }
            .toMap()
}
