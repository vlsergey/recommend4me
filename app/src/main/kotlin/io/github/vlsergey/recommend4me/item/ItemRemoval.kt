package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.author.authorFacetOf
import io.github.vlsergey.recommend4me.series.SeriesBinding
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.Works
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ItemRemoval::class.java)

/**
 * A WORK REMOVED FROM THE LIBRARY — gone from the site — with everything of it in every database: the source's (the
 * work, its texts, pictures, reviews, parts and every vector of them, the pages kept of it alone), the files of its
 * pictures, the user's answers and links, grades, marks and the site's signals, and what the model made of it
 * (predictions, chances, likeness). Nothing is kept to tell it was there: seen on the site again — removed by mistake —
 * it is made anew, as a work never seen.
 *
 * The databases are several, and no transaction spans them (#41): the work is kept in the queue as it is begun
 * ([Tasks.keys]) and done there once removed; what a stop or a failure cut short is finished by the queue
 * ([finishLeft]), at the next start of one the stop left. The rows of the other databases go first and the source's
 * item last, each removal of them done again of what is no more as of nothing: a removal cut short finds the item still
 * there and is done again whole.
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
    /** The works being removed now, on the threads removing them: the queue leaves them to those. */
    private val underWay = ConcurrentHashMap.newKeySet<ItemKey>()

    // What a stop left: finished by the queue as it starts again
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.type?.let { plan(it, Instant.now(), reason) } }
    }

    /** False when there is no such work. */
    fun remove(key: ItemKey): Boolean {
        val store = stores.source(key.source)?.takeIf { it.items.exists(key.id) } ?: return false
        val type = stores.typeOf(key.source)
        val kept = listOf(keyOf(key))
        underWay += key
        try {
            tasks.keys.want(removing(type.id), kept)
            // Of a removal done, nothing is left to it by then
            plan(type.id, Instant.now().plusMillis(LATER_MS), "removal")
            removeFrom(store, type, key)
            tasks.keys.done(removing(type.id), kept)
        } finally {
            underWay -= key
        }
        return true
    }

    private fun plan(type: String, due: Instant, reason: String) =
        tasks.plan(removing(type), due, reason) { finishLeft(type) }

    /**
     * The removals of works of the [type] a stop or a failure cut short, finished; those under way now left to their
     * threads.
     */
    private fun finishLeft(type: String) {
        val work = removing(type)
        val left = tasks.keys.wanted(work).filter { itemOf(it) !in underWay }
        if (left.isEmpty()) return
        left.forEach { k ->
            val key = itemOf(k)
            // A source whose plugin is gone: nothing of it is read any more to remove by
            val store = stores.source(key.source) ?: return@forEach
            val of = stores.typeOf(key.source)
            if (store.items.exists(key.id)) removeFrom(store, of, key) else forgetElsewhere(store, of, key)
        }
        tasks.keys.done(work, left)
        log.info("{}: {} removals of works a stop cut short finished", type, left.size)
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
        seriesBinding.refresh(type, type.series.worksOf(series).values.flatten() + type.works.worksOf(remaining).values)
        store.authors.works.changed(authors, Instant.now())
        log.info("{}: {} removed from the library, with everything of it", key.source, key.id)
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
        val KIND = KeyedKind.REMOVE_SITE_ITEMS

        fun removing(type: String) = Task(KIND, type = type)

        /** The key of a work kept in the queue: its source and its id. */
        const val SEP = '\t'

        fun keyOf(key: ItemKey) = "${key.source}$SEP${key.id}"

        fun itemOf(kept: String) = ItemKey(kept.substringBefore(SEP), kept.substringAfter(SEP).toLong())

        /** How long the queue waits before it looks for removals cut short: one done by then is not one. */
        const val LATER_MS = 60_000L
    }
}
