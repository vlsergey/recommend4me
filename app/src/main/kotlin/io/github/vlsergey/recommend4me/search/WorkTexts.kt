package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.item.SiteItemStage
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(WorkTexts::class.java)

/** Two source tasks. A change of the list, the dictionaries or the answers touches neither document. */
@Component
class WorkTexts(
    private val stores: Stores,
    private val plugins: Plugins,
    documents: SearchDocuments,
    private val tasks: Tasks,
    background: Background,
) {
    private val sources = SourceCatchUp(documents, background)

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(SITE) { left, reason -> left.work.source?.let { site(it, reason) } }
        tasks.resumption.resumes(CHAPTERS) { left, reason -> left.work.source?.let { chapters(it, reason) } }
    }

    /**
     * Of a type opened whose index of the search is not of the plugin's format, every item's document written again —
     * what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val provider = plugins.search ?: return
        if (provider.madeAt(event.type) != null) return
        stores.type(event.type)?.sources?.forEach {
            site(it.id, "searchFormat")
            chapters(it.id, "searchFormat")
        }
    }

    /** A site opened with items whose documents wait to be written: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        val made = plugins.search?.madeAt(s.type) ?: return
        if (s.itemStages.due(SiteItemStage.SITE_INDEXING, 1, made).isNotEmpty()) site(s.id, "start")
        if (s.itemStages.due(SiteItemStage.CHAPTER_INDEXING, 1, made).isNotEmpty()) chapters(s.id, "start")
    }

    /** What a site says of its items written: their documents written. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = site(event.source, "items")

    /** The texts of the items' chapters written: their documents written. */
    @EventListener fun chaptersWritten(event: SiteItemChapterChangeEvent) = chapters(event.source, "parts")

    private fun site(source: String, reason: String) =
        tasks.plan(Task(SITE, source = source), null, reason, priority = TaskPriority.BACKGROUND) {
            if (turn(source, SearchSection.SITE)) tasks.again("sweep")
        }

    private fun chapters(source: String, reason: String) =
        tasks.plan(Task(CHAPTERS, source = source), null, reason, priority = TaskPriority.BACKGROUND) {
            if (turn(source, SearchSection.CHAPTERS)) tasks.again("sweep")
        }

    private fun turn(source: String, section: SearchSection): Boolean {
        val provider = plugins.search
        val s = stores.source(source)
        val type = s?.let { stores.type(it.type) }
        if (provider == null || s == null || type == null) return false
        val stage =
            when (section) {
                SearchSection.SITE -> SiteItemStage.SITE_INDEXING
                SearchSection.CHAPTERS -> SiteItemStage.CHAPTER_INDEXING
            }
        val made = madeAt(provider, type)
        val at = Instant.now()
        val due = s.itemStages.due(stage, PORTION, made).map { it.id }
        if (due.isNotEmpty()) {
            val started = System.currentTimeMillis()
            sources.written(provider, type, s, due, section)
            s.itemStages.done(stage, due, at)
            val elapsed = System.currentTimeMillis() - started
            log.info("{}: indexed {} documents of {} in {} ms", source, due.size, section, elapsed)
        }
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

    companion object {
        private val SITE = KeyedKind.INDEX_SITE_FIELDS
        private val CHAPTERS = KeyedKind.INDEX_CHAPTER_TEXTS
        private const val PORTION = 1000
    }
}
