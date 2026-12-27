package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.ainotes.DigestsApi
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkDigest
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkDigest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.PluginWorkPages
import io.github.vlsergey.recommend4me.work.PluginWorks
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.http.ResponseEntity

/** THE DIGESTS OF THE PORTIONS OF THE WORKS' ITEMS (docs/tagging.md, section 5): written, read, deleted. */
class DigestsController(
    private val notes: AgentNotes,
    private val works: PluginWorks,
    private val pages: PluginWorkPages,
) : DigestsApi {
    private val digests
        get() = notes.digests

    internal fun chapterOrder(key: ItemKey) =
        pages.edition(key).parts.mapIndexed { index, part -> part.id to index }.toMap()

    internal fun recorded(key: ItemKey) = shown(works.workOf(key))

    override fun listWorkDigests(source: String, item: Long): ResponseEntity<List<WorkDigest>> {
        val rows = recorded(ItemKey(source, item)).groupBy { ItemKey(it.source, it.item) }
        return ResponseEntity.ok(rows.flatMap { (edition, entries) -> ordered(edition, entries) })
    }

    /** Parallel readers can finish out of order. Keep earlier summaries even if a chapter disappeared. */
    private fun ordered(edition: ItemKey, entries: List<WorkDigest>): List<WorkDigest> {
        if (entries.size < 2) return entries
        val order = chapterOrder(edition)
        return entries.sortedWith(
            compareBy({ order[it.firstPart] ?: Int.MAX_VALUE }, { order[it.lastPart] ?: Int.MAX_VALUE }, { it.id })
        )
    }

    override fun addWorkDigests(
        source: String,
        item: Long,
        newWorkDigest: List<NewWorkDigest>,
    ): ResponseEntity<List<WorkDigest>> {
        val key = ItemKey(source, item)
        val work = works.workOf(key)
        val written = newWorkDigest.map { NewDigest(it.firstPart, it.lastPart, it.text, it.reader) }
        val ids = digests.add(work, key, written, Instant.now())
        val byId = shown(work).associateBy { it.id }
        return ResponseEntity.ok(ids.map(byId::getValue))
    }

    override fun deleteWorkDigest(source: String, item: Long, id: Long): ResponseEntity<List<WorkDigest>> {
        val work = works.workOf(ItemKey(source, item))
        if (!digests.delete(work, id)) throw NoSuchElementException("No digest $id of the work $work")
        return listWorkDigests(source, item)
    }

    private fun shown(work: Long): List<WorkDigest> =
        digests.ofWork(work).map {
            WorkDigest(
                it.id,
                it.item.source,
                it.item.id,
                it.firstPart,
                it.lastPart,
                it.text,
                it.reader,
                it.saidAt.atOffset(ZoneOffset.UTC),
            )
        }
}
