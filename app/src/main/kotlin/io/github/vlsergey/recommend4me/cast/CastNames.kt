package io.github.vlsergey.recommend4me.cast

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.SiteItemStage
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.textvector.PhraseVectors
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(CastNames::class.java)

/** The texts of the casts of these items of a source were encoded: the models that read them read them anew. */
data class SiteItemCastEncodeEvent(val source: String, val ids: List<Long>)

/**
 * THE TEXTS OF THE SAID CASTS ENCODED — A TASK OVER THE ITEMS OF A SOURCE (owner, 2026-12-16: what is made of a site's
 * data listens to the change of the site's data, not to the index of the list): of the items whose data changed after
 * it did them ([SiteItemStage.CAST_NAME_ENCODING]; the one waiting longest first), or that it never did, the texts
 * every way of reading the casts asks for ([CastReader.encoded]) — the names, the pairings written so — encoded and
 * kept as the short texts are ([PhraseVectors]), a text once; a [PORTION] of them a turn ([turn]), planned again while
 * more are due, after every other work of the queue: every item dated done as its data were read, those of texts
 * encoded anew dated so ([io.github.vlsergey.recommend4me.worklist.WorkDatum.CAST_NAME_VECTORS]) — the index of the
 * list brings it in, and the fields read them ([CastReading]). In the queue of the computations ([Tasks]), never on the
 * thread of a request.
 */
@Component
class CastNames(
    private val stores: Stores,
    private val plugins: Plugins,
    private val phrases: PhraseVectors,
    private val tasks: Tasks,
    private val indexing: ListIndexing,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /** A site opened with items whose casts wait to be encoded: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        if (s.itemStages.due(STAGE, 1, Instant.EPOCH).isNotEmpty()) plan(s.id, "start")
    }

    /** What a site says of its items written: the texts of their casts encoded. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(event.source, "items")

    /** The texts of the casts of the items of the [source] planned, for the [reason]. */
    private fun plan(source: String, reason: String) =
        tasks.plan(
            Task(KIND, source = source),
            null,
            reason,
            priority = TaskPriority.WORKS,
        ) {
            if (turn(source)) tasks.again("sweep")
        }

    /**
     * ONE TURN: the next [PORTION] items of the [source] whose casts' texts are to be encoded, encoded; whether more is
     * left.
     */
    private fun turn(source: String): Boolean {
        val s = stores.source(source) ?: return false
        val at = Instant.now()
        val due = s.itemStages.due(STAGE, PORTION, Instant.EPOCH).map { it.id }
        if (due.isNotEmpty()) done(s, due, at)
        return due.size >= PORTION
    }

    /**
     * The casts of the items [ids] of the source [s] encoded, every one dated done of what it was [at], those of texts
     * encoded anew dated so.
     */
    private fun done(s: SourceStore, ids: List<Long>, at: Instant) {
        val made = if (encodes(s)) encode(s, ids) else emptyList()
        if (made.isNotEmpty()) events.publishEvent(SiteItemCastEncodeEvent(s.id, made))
        s.itemStages.done(STAGE, ids, at)
        indexing.itemsChanged(s, made, STAGE.output, "castNames")
    }

    /** Whether a way of reading asks for texts of the source's casts at all: it has a line, and a way is installed. */
    private fun encodes(store: SourceStore): Boolean =
        WorkCasts.facetOf(store) != null && plugins.castReaders.isNotEmpty()

    /**
     * The texts of the casts of the items [ids] of the [store] not encoded yet, encoded now; the items that had any.
     */
    private fun encode(store: SourceStore, ids: Collection<Long>): List<Long> {
        val facet = WorkCasts.facetOf(store) ?: return emptyList()
        val entries = store.items.facetsOf(ids).mapValues { it.value[facet].orEmpty() }
        val texts =
            WorkCasts.of(store, facet, entries).mapValues { (_, cast) ->
                plugins.castReaders.flatMap { it.encoded(cast) }.distinct()
            }
        val missing = phrases.missing(store, texts.values.flatten())
        if (missing.isNotEmpty()) {
            val started = System.currentTimeMillis()
            phrases.of(store, missing)
            log.info(
                "{}: {} names of the casts of {} works encoded in {} ms",
                store.id,
                missing.size,
                entries.size,
                System.currentTimeMillis() - started,
            )
        }
        val fresh = missing.toHashSet()
        return texts.filterValues { list -> list.any { it in fresh } }.keys.toList()
    }

    private companion object {
        private val KIND = KeyedKind.ENCODE_SITE_ITEM_CASTS

        /** The items a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** What it is of a site's item, by the dates of its row. */
        private val STAGE = SiteItemStage.CAST_NAME_ENCODING
    }
}
