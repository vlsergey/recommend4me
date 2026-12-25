package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.author.AuthorWorksChangeEvent
import io.github.vlsergey.recommend4me.author.authorFacetOf
import io.github.vlsergey.recommend4me.series.SeriesBinding
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.Works
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ItemRemoval::class.java)

/**
 * A WORK REMOVED FROM THE LIBRARY — gone from the site — with everything of it in every database: the source's (the
 * work, its texts, pictures, reviews, parts and every vector of them, the pages kept of it alone), the files of its
 * pictures, the user's answers and links, grades, marks and the site's signals, and what the model made of it
 * (predictions, chances, likeness). Nothing is kept to tell it was there: seen on the site again — removed by mistake —
 * it is made anew, as a work never seen.
 *
 * The databases are several, and no transaction spans them (#41; owner, 2026-12-15: "removals through journals, or soft
 * deletes followed by the deletion of the rows"): a removal asked is only journaled in the site's file
 * ([RemovedItems.begun]), and the work of the queue of the source removes what the journal says waits, the rows of the
 * other databases first and the source's item last, marking each gone as its item goes ([removeWaiting]) — the one way
 * a work is removed. A stop in the middle leaves the journal as it was: the work, resumed, removes what is left of it,
 * each removal done again of what is no more as of nothing. The documents of the item in the index of the list and of
 * the search are taken out by the journal too, once it is gone.
 *
 * What is learnt of all the works together — the model, the directions of the sets — is made again without it: the
 * change is told as any other.
 */
@Component
class ItemRemoval(
    private val stores: Stores,
    private val works: Works,
    private val seriesBinding: SeriesBinding,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
) {
    // What the last run of the application left undone of it planned again by the queue
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /** The removal of the work [key] journaled and told ([SiteItemRemovalAskEvent]); false when there is none such. */
    fun remove(key: ItemKey): Boolean {
        val store = stores.source(key.source)?.takeIf { it.items.exists(key.id) } ?: return false
        store.removedItems.begun(key.id, Instant.now())
        events.publishEvent(SiteItemRemovalAskEvent(key.source))
        return true
    }

    /** Removals of works of a source journaled: those the journal says wait removed. */
    @EventListener fun asked(event: SiteItemRemovalAskEvent) = plan(event.source, "removal")

    /** A site's file opened whose journal holds removals not done — begun as the application stopped —: done. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        if (stores.source(event.source)?.removedItems?.removing(1)?.isNotEmpty() == true) plan(event.source, "start")
    }

    private fun plan(source: String, reason: String) =
        tasks.plan(Task(KIND, source = source), Instant.now(), reason) { removeWaiting(source) }

    /** The works of the [source] the journal says wait to be removed ([RemovedItems.removing]), a portion of them. */
    private fun removeWaiting(source: String) {
        // A source whose plugin is gone: nothing of it is read any more to remove by
        val store = stores.source(source) ?: return
        val of = stores.typeOf(source)
        val waiting = store.removedItems.removing(PORTION)
        waiting.forEach { id ->
            val key = ItemKey(source, id)
            if (store.items.exists(id)) removeFrom(store, of, key)
            else {
                forgetElsewhere(store, of, key)
                store.removedItems.gone(id, Instant.now())
            }
        }
        if (waiting.isNotEmpty()) log.info("{}: {} works removed from the library", source, waiting.size)
        if (waiting.size == PORTION) tasks.again("portion")
    }

    /** The work [key] of the [store] removed, with everything of it in every database. */
    private fun removeFrom(store: SourceStore, type: TypeStore, key: ItemKey) {
        // Of its work, before the item goes: whether it is graded, the items of it left
        val graded = store.ratings.ofItem(key.id).isNotEmpty()
        val remaining = works.ofKeys(type, listOf(key)).members(key).filter { it != key }
        // The series of its work, before the work may go with it: made anew of the works left; its authors, whose
        // lists of works change
        val series = type.works.worksOf(listOf(key)).values.let(type.series::ofWorks).values
        val authors =
            authorFacetOf(store)
                ?.let { store.items.facets(key.id)[it] }
                .orEmpty()
                .let { store.authors.bindingsOf(store.id, it).values }
        forgetElsewhere(store, type, key)
        // The files of its pictures, then the item: their names are in the rows that go with it
        store.files.delete(store.pictures.sync(key.id, emptyList()).orphans)
        store.items.remove(key.id)
        store.removedItems.gone(key.id, Instant.now())
        seriesBinding.afterRemoval(
            type,
            type.series.worksOf(series).values.flatten() + type.works.worksOf(remaining).values,
        )
        store.authors.works.changed(authors, Instant.now())
        if (authors.isNotEmpty()) events.publishEvent(AuthorWorksChangeEvent)
        events.publishEvent(SiteItemRemoveEvent(type.id, key.source, key.id, remaining, graded))
    }

    /**
     * Everything of the work [key] outside the source's database, the texts of its parts kept outside any, and the
     * pages kept of it — their rows name it still once its item went, and the HTML outside is found by them.
     */
    private fun forgetElsewhere(store: SourceStore, type: TypeStore, key: ItemKey) {
        store.pages.forget(key.id)
        store.parts.forget(key.id)
        store.reviews.forget(key.id)
        store.reviewVectors.forget(key.id)
        store.signals.forget(key.id)
        // A word on a match of a mark of any source may name it
        type.sources.forEach { it.marks.forget(key) }
        type.models.forget(key)
        type.likeness.forget(key)
        type.searchJudgments.forget(key)
        type.searchScores.forget(key)
        type.works.forget(key)
    }

    private companion object {
        private val KIND = KeyedKind.REMOVE_SITE_ITEMS

        /** The works removed a run at most. */
        const val PORTION = 100
    }
}
