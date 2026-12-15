package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.manner.AuthorMannerChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(WordsPerCharFitting::class.java)

/**
 * WHEN THE MODEL OF HOW MANY WORDS A SITE ITEM HAS TO A CHARACTER IS FITTED AGAIN ([WordsPerCharLearning]): in the
 * queue of the computations, only when the items whose documents the index of the list wrote anew give it something to
 * learn of ([GivenExamples]) — it learns of what the index holds —, the tops of normalized authors are made again —
 * what their texts are made of —, the tags are bound anew, or none is kept as the application starts: a change of any
 * other item asks nothing of it (owner, 2026-11-20: "no new information appeared — there must be no model fit"). What
 * came is dated beside the model kept, when examples last came beside when it was fitted ([WorkSizeRepository.waits];
 * owner, 2026-12-15: "task arguments are not allowed").
 */
@Service
class WordsPerCharFitting(
    private val stores: Stores,
    private val tasks: Tasks,
    private val learning: WordsPerCharLearning,
) {

    /**
     * The model fitted when it waits — none kept, or examples it learns of came after it was fitted
     * ([WorkSizeRepository.waits]); else nothing.
     */
    private fun fitWhenNew(reads: WholeReads, type: TypeStore) {
        val at = Instant.now()
        if (!type.sizes.waits()) return
        learning.fit(reads, type, at)
    }

    // --- In the background ---

    // What the last run of the application left undone of it: planned again by the queue at its start — whether the
    // model waits kept with it
    init {
        tasks.resumption.resumes(FITTING) { left, reason ->
            left.work.type?.let(stores::type)?.let { plan(it, reason) }
        }
    }

    /**
     * The documents of items written to the index of the list — what the model learns of is read there
     * ([SizeExamples]): their numbers, their texts, their languages and tags as answered.
     */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        val type = stores.type(event.type) ?: return
        if (event.items.isNotEmpty() && type.hasSizes() && GivenExamples.of(type, event.items).any) came(type, "items")
    }

    /**
     * The tops of normalized authors made again: what their texts are made of, a feature of their works
     * ([SizeExamples]), may have changed.
     */
    @EventListener
    fun authorsChanged(event: AuthorMannerChangeEvent) {
        stores.type(event.type)?.let { came(it, "manner") }
    }

    /** The tags bound anew: the features of any item may have changed. */
    @EventListener
    fun tagsChanged(event: TagChangeEvent) {
        stores.type(event.type)?.let { came(it, "tags") }
    }

    /**
     * A type opened: of one whose sites state sizes and whose model waits — none kept, never fitted or let go by a
     * migration as of features no longer the model's (V73), or examples came after it was fitted — the model fitted,
     * what the data say.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        if (type.hasSizes() && type.sizes.waits()) plan(type, "start")
    }

    /** Examples the model learns of came, for the [reason]: dated, the model fitted again. */
    private fun came(type: TypeStore, reason: String) {
        if (!type.hasSizes()) return
        type.sizes.examplesCame(Instant.now())
        plan(type, reason)
    }

    private fun plan(type: TypeStore, reason: String) {
        // Due at once, no quiet: the items of the sites are written all the time, and a quiet put off by every write
        // never came (2026-11-20, two hours planned); planned again while it waits its turn, it is that one
        tasks.plan(Task(FITTING, type = type.id), Instant.now(), reason) { reads -> fitWhenNew(reads, type) }
    }

    companion object {
        private val FITTING = WholeKind.MEASURE_WORK_SIZES
    }
}
