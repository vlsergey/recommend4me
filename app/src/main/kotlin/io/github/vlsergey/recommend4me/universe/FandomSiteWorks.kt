package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FandomSiteWorks::class.java)

/**
 * THE WORKS OF EVERY SITE'S FANDOM, COUNTED IN THE QUEUE AND KEPT ([FandomSites.works]) — what the screens of the
 * universes show and sort by, read, never counted at a request (user, 2026-11-17: a universe's screen counted the
 * values of every item of every site, 5 s). A site's fandom keeps when the works naming it changed and when they were
 * counted (owner, 2026-12-15: "task arguments are not allowed"): the works of a site written date its fandoms, and the
 * work counts those waiting — never counted since they were bound, or changed after —, the one waiting longest first, a
 * [PORTION] a turn, a quiet after the writing. A work that leaves a fandom leaves its count one too high till its
 * fandom is counted again.
 */
@Component
class FandomSiteWorks(private val stores: Stores, private val tasks: Tasks) {

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(CHANGED) { _, reason -> planChanged(reason) }
    }

    /**
     * The sites' fandoms waiting to be counted — bound and never counted, or their works changed after — counted: what
     * the data say, not a counting "just in case" (owner, 2026-11-19: every universe showed 0 works, none of the sites'
     * fandoms ever counted).
     */
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        if (fandoms()?.sites?.counting?.countingWaits(1).orEmpty().isNotEmpty()) planChanged(UNCOUNTED)
    }

    private fun planChanged(reason: String) =
        tasks.plan(CHANGING, Instant.now().plusSeconds(QUIET_SECONDS), reason) {
            if (countWaiting()) tasks.again("portion")
        }

    @EventListener
    fun itemsChanged(event: SiteItemWriteEvent) {
        val (store, facet) = sites().firstOrNull { it.first.id == event.source && event.ids.isNotEmpty() } ?: return
        val keys = store.items.facetsOf(event.ids).values.flatMap { it[facet].orEmpty() }
        val fandoms = fandoms()
        if (keys.isEmpty() || fandoms == null) return
        fandoms.sites.counting.worksChanged(keys.map { SiteFandomRef(store.id, it) }, Instant.now())
        planChanged("items")
    }

    /** Every source of every type with universes that has the site's fandoms, with the key of that facet. */
    private fun sites(): List<Pair<SourceStore, String>> =
        stores.types
            .filter { it.type.universes }
            .flatMap { it.sources }
            .mapNotNull { s -> UniverseFacet.fandomFacet(s.schema)?.let { s to it } }

    private fun fandoms(): FandomRepository? = stores.types.firstOrNull { it.type.universes }?.universes?.fandoms

    /** The works of the next [PORTION] sites' fandoms waiting counted again and kept; whether more are left. */
    private fun countWaiting(): Boolean {
        val fandoms = fandoms()
        val at = Instant.now()
        val taken = fandoms?.sites?.counting?.countingWaits(PORTION).orEmpty()
        if (fandoms == null || taken.isEmpty()) return false
        val asked = taken.groupBy({ it.source }, { it.key })
        val started = System.currentTimeMillis()
        val counted = HashMap<SiteFandomRef, Int>()
        sites().forEach { (s, facet) ->
            val keys = asked[s.id] ?: return@forEach
            val uses = s.items.valueUsesOf(facet, keys)
            keys.forEach { key -> counted[SiteFandomRef(s.id, key)] = uses[key] ?: 0 }
        }
        // Of a site no longer read, its fandoms counted as they stand: none of them waits for nothing
        taken.filter { it !in counted }.forEach { counted[it] = 0 }
        fandoms.sites.counting.keepWorks(counted, at)
        log.info("the works of {} sites' fandoms counted in {} ms", counted.size, System.currentTimeMillis() - started)
        return taken.size == PORTION
    }

    private companion object {
        /** The works of the sites' fandoms waiting counted: of the works written, of those not counted yet. */
        private val CHANGED = KeyedKind.COUNT_FANDOM_WORKS
        private val CHANGING = Task(CHANGED)

        /** The sites' fandoms a turn counts. */
        const val PORTION = 5000

        /** Why every fandom is counted at a start: one bound is not counted yet. */
        const val UNCOUNTED = "uncounted"

        /** The quiet after a change of the works before their fandoms are counted: an import's batches at once. */
        const val QUIET_SECONDS = 30L
    }
}
