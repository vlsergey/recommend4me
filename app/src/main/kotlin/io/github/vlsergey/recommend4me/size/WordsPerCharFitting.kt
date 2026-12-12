package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.manner.AuthorMannerChangeEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(WordsPerCharFitting::class.java)

/**
 * WHEN THE MODEL OF HOW MANY WORDS A SITE ITEM HAS TO A CHARACTER IS FITTED AGAIN ([WordsPerCharLearning]): in the
 * queue of the computations, only when the items a change names give it something to learn of ([GivenExamples]), the
 * tops of normalized authors are made again — what their texts are made of —, the tags are bound anew, or none is kept
 * as the application starts: a change of any other item asks nothing of it (owner, 2026-11-20: "no new information
 * appeared — there must be no model fit").
 */
@Service
class WordsPerCharFitting(
    private val stores: Stores,
    private val tasks: Tasks,
    private val learning: WordsPerCharLearning,
) {

    /**
     * The model fitted when what waits asks it ([EVERY]), or one of the items it names gives it something to learn of;
     * else nothing.
     */
    private fun fitWhenNew(reads: WholeReads, type: TypeStore) {
        val work = Task(FITTING, type = type.id)
        val taken = tasks.keys.wanted(work)
        if (taken.isEmpty()) return
        val given = GivenExamples.of(type, taken.filter { it != EVERY }.map(ItemKey::parse))
        val asked = EVERY in taken || given.any
        log.info(
            "{}: of the {} items named{}, the examples of the words to a character — {}: {}",
            type.id,
            taken.size - (if (EVERY in taken) 1 else 0),
            if (EVERY in taken) " and every one asked" else "",
            given,
            if (asked) "fitted again" else "nothing new",
        )
        if (asked) learning.fit(reads, type)
        tasks.keys.done(work, taken)
    }

    // --- In the background ---

    // What the last run of the application left undone of it: planned again by the queue at its start — what it was
    // to be done of the queue kept; of no model kept yet, the model fitted
    init {
        tasks.resumption.resumes(FITTING) { left, reason ->
            left.work.type?.let(stores::type)?.let {
                plan(it, if (it.sizes.model().fitted) emptyList() else listOf(EVERY), reason)
            }
        }
    }

    @EventListener fun itemsChanged(event: SiteItemWriteEvent) = named(event.source, event.ids, "items")

    @EventListener fun partsSaved(event: SiteItemChapterChangeEvent) = named(event.source, event.ids, "parts")

    /**
     * The tops of normalized authors made again: what their texts are made of, a feature of their works
     * ([SizeExamples]), may have changed.
     */
    @EventListener
    fun authorsChanged(event: AuthorMannerChangeEvent) {
        stores.type(event.type)?.let { plan(it, listOf(EVERY), "manner") }
    }

    /** A language or a tag answered on: a feature of the item's ([SizeExamples]); no other field is. */
    @EventListener
    fun answered(event: WorkFieldChangeEvent) {
        val s = stores.source(event.source) ?: return
        if (event.facet == StandardLanguages.KEY || event.facet in s.tagFacets)
            named(event.source, event.itemIds, "answer")
    }

    /** The tags bound anew: the features of any item may have changed. */
    @EventListener
    fun tagsChanged(event: TagChangeEvent) {
        stores.type(event.type)?.let { plan(it, listOf(EVERY), "tags") }
    }

    /**
     * A type opened: of one whose sites state sizes and of no model kept — never fitted, or let go by a migration as of
     * features no longer the model's (V73) — the model fitted, what the data say.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        if (type.hasSizes() && !type.sizes.model().fitted) plan(type, listOf(EVERY), "start")
    }

    /** The items [ids] of the [source] changed, for the [reason]. */
    private fun named(source: String, ids: List<Long>, reason: String) =
        plan(stores.typeOf(source), ids.map { ItemKey(source, it).toString() }, reason)

    private fun plan(type: TypeStore, keys: List<String>, reason: String) {
        if (!type.hasSizes()) return
        val work = Task(FITTING, type = type.id)
        if (keys.isNotEmpty()) tasks.keys.want(work, keys)
        // Due at once, no quiet: the items of the sites are written all the time, and a quiet put off by every write
        // never came (2026-11-20, two hours planned); planned again while it waits its turn, it is that one
        tasks.plan(work, Instant.now(), reason) { reads -> fitWhenNew(reads, type) }
    }

    companion object {
        private val FITTING = WholeKind.MEASURE_WORK_SIZES

        /** What waits asking the model fitted whatever the items: no item's key. */
        private const val EVERY = "*"
    }
}
