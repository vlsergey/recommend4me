package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemStage
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.SiteItemValueChangeEvent
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(WorkTexts::class.java)

/**
 * THE DOCUMENTS OF THE SEARCH BY WORDS — A TASK OVER THE ITEMS OF A SOURCE (owner, 2026-12-16: "the updating of the
 * full-text index should not depend on the index of the list", "split by the sites, as the fields of the works by the
 * models"; docs/computations.md, 9 and 10): of the items whose texts, other data, chapters or values changed after it
 * wrote their documents ([SiteItemStage.SEARCH_INDEXING]; the one waiting longest first), that it never wrote, or wrote
 * before the index of their type was made — what is searched by meaning, the full-text vectors of the windows, is not
 * in the documents —; a [PORTION] of them a turn ([turn]), planned again while more are due, after every other work of
 * the queue: their documents brought into the search plugin's index of their type ([SourceCatchUp]: of the site's and
 * the user's values alone), every item dated done as its data were read. An index of the plugin not of its format
 * ([SearchProvider.madeAt]) is made anew empty as the first turn of its type begins, and every item's document written
 * again since.
 */
@Component
class WorkTexts(
    private val stores: Stores,
    private val plugins: Plugins,
    private val documents: SearchDocuments,
    private val tasks: Tasks,
    background: Background,
) {
    private val sources = SourceCatchUp(documents, background)

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /**
     * Of a type opened whose index of the search is not of the plugin's format, every item's document written again —
     * what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val provider = plugins.search ?: return
        if (provider.madeAt(event.type) != null) return
        stores.type(event.type)?.sources?.forEach { plan(it.id, "searchFormat") }
    }

    /** A site opened with items whose documents wait to be written: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        val made = plugins.search?.madeAt(s.type) ?: return
        if (s.itemStages.due(STAGE, 1, made).isNotEmpty()) plan(s.id, "start")
    }

    /** What a site says of its items written: their documents written. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(event.source, "items")

    /** The texts of the items' chapters written: their documents written. */
    @EventListener fun chaptersWritten(event: SiteItemChapterChangeEvent) = plan(event.source, "parts")

    /** The values the items' works are given changed: their documents written. */
    @EventListener fun valuesChanged(event: SiteItemValueChangeEvent) = plan(event.source, "relisted")

    /** The documents of the items of the [source] planned, for the [reason]: after every other work of the queue. */
    private fun plan(source: String, reason: String) =
        tasks.plan(Task(KIND, source = source), null, reason, priority = TaskPriority.WORKS) {
            if (turn(source)) tasks.again("sweep")
        }

    /**
     * ONE TURN: the next [PORTION] items of the [source] whose documents are to be written, written; whether more is
     * left. Of no search, none.
     */
    internal fun turn(source: String): Boolean {
        val provider = plugins.search
        val s = stores.source(source)
        val type = s?.let { stores.type(it.type) }
        if (provider == null || s == null || type == null) return false
        val at = Instant.now()
        val due = s.itemStages.due(STAGE, PORTION, madeAt(provider, type)).map { it.id }
        if (due.isNotEmpty()) written(provider, type, s, due, at)
        return due.size >= PORTION
    }

    /**
     * When the index of the search of the [type] was made: one not of the plugin's format made anew empty first, every
     * item of every source of the type written again since.
     */
    private fun madeAt(provider: SearchProvider, type: TypeStore): Instant =
        provider.madeAt(type.id)
            ?: run {
                provider.rebuild(type.id, emptySequence())
                provider.madeAt(type.id) ?: Instant.now()
            }

    /** The documents of the items [ids] of the source [s] brought into the index of the search, dated done [at]. */
    private fun written(provider: SearchProvider, type: TypeStore, s: SourceStore, ids: List<Long>, at: Instant) {
        val started = System.currentTimeMillis()
        val written = sources.written(provider, type, ids.map { ItemKey(s.id, it) })
        s.itemStages.done(STAGE, ids, at)
        log.info(
            "{}: the documents of the search of {} items brought in in {} ms, {} of them written again",
            s.id,
            ids.size,
            System.currentTimeMillis() - started,
            written,
        )
    }

    companion object {
        /** The task of the queue writing the items' documents of the search. */
        private val KIND = KeyedKind.INDEX_WORK_TEXTS

        /** The items a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** What it is of a site's item, by the dates of its row. */
        private val STAGE = SiteItemStage.SEARCH_INDEXING
    }
}
