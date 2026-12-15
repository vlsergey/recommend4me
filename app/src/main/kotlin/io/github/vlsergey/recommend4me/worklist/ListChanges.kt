package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.work.WorkClusters
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ListChanges::class.java)

/**
 * WHAT OF A SOURCE WAITS TO BE WRITTEN TO THE INDEX OF THE LIST, a portion at a time (owner, 2026-12-15: "there must be
 * no tasks of several anchors; make it dates by the model of the data too"): the items changed after it wrote them,
 * never written, or asked to be written anew of what their works or the dictionaries changed, the one waiting longest
 * first ([io.github.vlsergey.recommend4me.item.ItemChanges.waiting]), with every item of their works, of any source —
 * what [ListIndexing] writes anew.
 */
internal object ListChanges {

    /**
     * One portion: the items to be written, by source ([named]); those waiting it took ([taken]), dated written once it
     * is; whether more wait after them ([more]).
     */
    class Portion(val named: Map<String, Set<Long>>, val taken: List<Long>, val more: Boolean)

    /**
     * The next portion of the source [s], of at most [limit] items waiting: with every item of their works as the works
     * of them read by their keys tell ([clustersOf]).
     */
    fun next(s: SourceStore, clustersOf: (Collection<ItemKey>) -> WorkClusters, limit: Int): Portion {
        val waiting = s.changes.waiting(limit)
        val keys = waiting.map { ItemKey(s.id, it) }
        // With every item of their works: of the works of these items alone, never of every work of several
        val clusters = clustersOf(keys)
        val named =
            keys
                .flatMapTo(HashSet()) { clusters.members(it) }
                .groupBy({ it.source }, { it.id })
                .mapValues { it.value.toSet() }
        log.info(
            "{}: waiting to be written to the index of the list {}; named with their works' items {}",
            s.id,
            waiting.size,
            named.mapValues { it.value.size },
        )
        return Portion(named, waiting, waiting.size >= limit)
    }
}
