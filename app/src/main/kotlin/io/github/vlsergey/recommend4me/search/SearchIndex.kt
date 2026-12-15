package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemRemoveEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(SearchIndex::class.java)

/**
 * THE INDEX OF THE SEARCH, the search plugin's, kept of the works there are: the documents of the works are written by
 * the tasks over the works ([WorkTexts]); the document of a site's item removed is taken out here, in the background,
 * shortly after the removals go quiet — a search never waits for it, a work of the site. The items waiting are
 * journaled in the site's file ([io.github.vlsergey.recommend4me.item.RemovedItems]): a stop leaves them to the next
 * start.
 */
@Service
class SearchIndex(
    private val stores: Stores,
    private val plugins: Plugins,
    private val tasks: Tasks,
) {
    /** A site's item removed: its document taken out of the index of the search. */
    @EventListener
    fun removed(event: SiteItemRemoveEvent) = plan(event.source, Instant.now().plusMillis(QUIET_MS), "removal")

    private fun plan(source: String, due: Instant, reason: String) =
        tasks.plan(Task(KIND, source = source), due, reason) { removeWaiting(source) }

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, Instant.now(), reason) } }
    }

    /** The scores of another reranker are of another model: read again as asked for. */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        plugins.reranker()?.let { r -> stores.type(event.type)?.searchScores?.keepOnly(r.id) }
    }

    /**
     * The documents of the items of the [source] removed, as the removals journaled them, taken out, a portion at a
     * time; of no search, nothing to take out of.
     */
    private fun removeWaiting(source: String) {
        val s = stores.source(source) ?: return
        val at = Instant.now()
        val waiting = s.removedItems.unsearching(PORTION + 1)
        val taken = waiting.take(PORTION)
        if (taken.isEmpty()) return
        plugins.search?.remove(stores.typeOf(source).id, taken.map { ItemKey(source, it) })
        s.removedItems.unsearched(taken, at)
        log.info("{}: {} documents of items removed taken out of the search", source, taken.size)
        if (waiting.size > PORTION) tasks.again("portion")
    }

    private companion object {
        private val KIND = KeyedKind.REMOVE_SITE_ITEM_TEXTS

        /** The documents taken out a run at most. */
        const val PORTION = 1000

        /** The quiet after the last removal of an item before the documents are taken out. */
        const val QUIET_MS = 2000L
    }
}
