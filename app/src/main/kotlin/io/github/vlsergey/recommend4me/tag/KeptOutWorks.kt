package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemRemoval
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(KeptOutWorks::class.java)

/** The works kept now a tag keeping its works out would remove, and the graded among them. */
class KeptOutCount(val works: Int, val graded: Int)

/**
 * WORKS KEPT OUT OF THE LIBRARY BY THEIR TAGS (user, 2026-11-13), by the user's word alone, never by the code: a
 * normalized tag the user says keeps its works out ([TagKeepOut.set]) — and every tag under it — of every site, the
 * normalized tags filtered globally. One path for every site: the moment any site writes a work's tags — a page read in
 * the browser, a work downloaded, a catalogue crawled — and one of them is bound to such a tag, the work is removed
 * with everything of it ([ItemRemoval]), and the site's other writes of it are not kept ([keepsOut]). Said so, every
 * work of it kept now is removed in the background ([removeKept]). Of the sites' own tags alone: a tag the user or the
 * model gave a work keeps nothing out.
 */
@Component
class KeptOutWorks(
    private val normalization: TagNormalization,
    /** Got when asked for: the removal reads the sources, and the sources' writes ask this. */
    private val removal: ObjectProvider<ItemRemoval>,
    private val tasks: Tasks,
) {
    // The tags a stop left whose works were to be removed: their works removed as the queue starts again
    init {
        tasks.resumption.resumes(REMOVING.kind) { _, reason -> normalization.scope()?.let { plan(it, reason) } }
    }

    /** Tags whose works kept wait to be removed — what the data say —: removed. */
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        val scope = normalization.scope() ?: return
        if (scope.tags.keepOut.removalWaits().isNotEmpty()) plan(scope, "start")
    }

    /**
     * Whether the values of the [facet] the source [store] just wrote keep their work out: the facet the source's tags
     * are, and a value of it bound to a tag that keeps its works out, or to one under such. Its tags new are bound by
     * then: the write's own event binds them first.
     */
    fun keepsOut(store: SourceStore, facet: String, values: List<FacetValue>): Boolean {
        val scope = normalization.scope()
        val own = scope?.let { normalization.siteFacetOf(store, it.facet) }
        if (scope == null || own != facet || values.isEmpty()) return false
        val out = keptOut(scope)
        val siteTags = if (out.isEmpty()) emptySet() else scope.tags.keepOut.siteTags(store.id, out)
        return values.any { it.key in siteTags }
    }

    /** The writes of the source [store] [items], the works their tags keep out not kept ([KeptOutItems]). */
    fun guard(store: SourceStore, items: ItemStore): ItemStore =
        KeptOutItems(items) { facet, values -> keepsOut(store, facet, values) }

    /** Every tag that keeps its works out, and every tag under one: the keys. */
    private fun keptOut(scope: TagScope): Set<String> {
        val roots = scope.tags.keepOut.tags()
        if (roots.isEmpty()) return roots
        // The tags under them by the keys of the links, a level at a time
        val hierarchy = TagHierarchy(scope.tags.relations.keyed())
        return roots + roots.flatMap { hierarchy.descendantsOfKey(it) }
    }

    /**
     * The works of every site kept now that the tag [tag] and the tags under it keep out: of every source, its items.
     */
    private fun keptOfTag(scope: TagScope, tag: String): Map<SourceStore, Set<Long>> {
        val keys = setOf(tag) + TagHierarchy(scope.tags.relations.keyed()).descendantsOfKey(tag)
        return scope.sources.associateWith { s ->
            val facet = normalization.siteFacetOf(s, scope.facet)
            val siteTags = scope.tags.keepOut.siteTags(s.id, keys)
            if (facet == null || siteTags.isEmpty()) emptySet()
            else s.items.itemsWith(facet, siteTags).values.flatten().toSet()
        }
    }

    /** How many works the tag [tag] keeping its works out would remove, and how many of them the user graded. */
    fun count(scope: TagScope, tag: String): KeptOutCount {
        val kept = keptOfTag(scope, tag)
        return KeptOutCount(
            kept.values.sumOf { it.size },
            // The grades of the works kept out alone, by their keys
            kept.entries.sumOf { (s, ids) -> s.ratings.ofItems(ids).mapTo(HashSet()) { it.itemId }.size },
        )
    }

    /**
     * Every work kept now that a tag said to keep its works out keeps out removed, in the background — in the queue of
     * the computations, what the models made of the works going with them. The tag keeps when it was said so and when
     * its works were removed (owner, 2026-12-15: "task arguments are not allowed"): a stop leaves it waiting to the
     * next start.
     */
    fun removeKept(scope: TagScope) = plan(scope, "tagKeptOut")

    private fun plan(scope: TagScope, reason: String) {
        // A failure is told in the log by the queue, and the word said again removes what is left
        tasks.plan(REMOVING, null, reason) {
            scope.tags.keepOut.removalWaits().forEach { t ->
                val at = Instant.now()
                val found = keptOfTag(scope, t)
                found.forEach { (s, ids) -> ids.forEach { removal.getObject().remove(ItemKey(s.id, it)) } }
                scope.tags.keepOut.worksRemoved(t, at)
                log.info("The tag {} keeps its works out: {} works to be removed", t, found.values.sumOf { it.size })
            }
        }
    }

    private companion object {
        private val REMOVING = Task(KeyedKind.KEEP_OUT_WORKS)
    }
}
