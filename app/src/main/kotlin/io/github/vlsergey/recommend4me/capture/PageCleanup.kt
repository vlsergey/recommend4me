package io.github.vlsergey.recommend4me.capture

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.api.model.TaskResultKey
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskRecords
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** A site has read a page and kept the keys of the information it supplies. */
data class SitePageReadEvent(val source: String)

/**
 * Remove a saved page only when later pages of the same site cover every key it supplies. The start of the last
 * successful run identifies newly read keys. Checking their coverage also needs older pages, since several captures on
 * different days can finish covering the same page.
 */
@Component
class PageCleanup(private val stores: Stores, private val tasks: Tasks, private val records: TaskRecords) {
    init {
        tasks.resumption.resumes(WholeKind.CLEAN_CAPTURED_PAGES) { left, reason ->
            left.work.source?.let { schedule(it, reason, null) }
        }
    }

    @EventListener fun read(event: SitePageReadEvent) = schedule(event.source, PAGE_KEPT, lastScan(event.source))

    /** Includes a migration's first set of keys and a save interrupted before its event reached the queue. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val pages = stores.source(event.source)?.pages ?: return
        val since = lastScan(event.source)
        if (pages.cleanupDue(since)) schedule(event.source, "start", since)
    }

    private fun lastScan(source: String): Instant? =
        records
            .lastRun(Task(WholeKind.CLEAN_CAPTURED_PAGES, source = source))
            ?.takeUnless { it.failed || it.givenUp || it.wentOn }
            ?.began

    private fun schedule(source: String, reason: String, since: Instant?) {
        val due = Instant.now().plusSeconds(QUIET_SECONDS)
        tasks.plan(
            Task(WholeKind.CLEAN_CAPTURED_PAGES, source = source),
            due,
            reason,
            priority = TaskPriority.BACKGROUND,
            anchor = since?.toString(),
        ) { reads ->
            val pages = stores.source(source)?.pages ?: return@plan
            val removed = pages.cleanup(reads, tasks.running?.anchor?.let(Instant::parse))
            if (removed == null) tasks.again(PAGE_KEPT)
            else tasks.running?.result(TaskResultKey.PAGES_REMOVED, removed.toLong())
        }
    }

    private companion object {
        const val PAGE_KEPT = "pageKept"

        /** One scan after a sequence of captures from a site. */
        const val QUIET_SECONDS = 30L
    }
}
