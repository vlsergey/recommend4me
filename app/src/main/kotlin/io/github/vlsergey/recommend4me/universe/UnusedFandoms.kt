package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(UnusedFandoms::class.java)

/**
 * A SITE'S FANDOM NO WORK OF ITS SITE HAS ANY MORE (user, 2026-11-14) — a key the site's pages gave up for another, a
 * part of a name a line was cut at wrong:
 * - goes with its universe when the two are one to one: the universe of no other site's fandom and of no entry of a
 *   catalogue (Wikidata) — two keys of one site of one name, both of no works, one fandom seen ("Mandy" and
 *   "book/Mandy"). Never a universe the user said anything of: named it, put it under or above another, told it apart,
 *   read its characters, answered a work with it;
 * - goes alone, its universe staying, when the universe has another fandom of the same site of the same name that works
 *   have: the one the works have now ("Supergirl" and "tv/Supergirl" of fanfiction.net — two of one seen).
 *
 * A site's fandom of no works in a universe with others of other names stays.
 *
 * And its mirror: a site's fandom works have that is bound to no universe — of works written with no event, as a
 * migration of a source's file keyed them anew (ficbook's V6 gave the dump's works the site's addresses of their
 * fandoms; "movies_and_tv_series/advokat_djjavola", 2026-12-01, was shown by no universe and could not be bound) — is
 * asked of the queue to be bound as the fandoms of the works written are ([SiteFandomsLeft]).
 */
@Component
class UnusedFandoms(private val stores: Stores, private val tasks: Tasks, private val left: SiteFandomsLeft) {

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(LETTING_GO.kind) { _, reason -> plan(reason) }
    }

    /**
     * The works of a site with fandoms written: a fandom may be no work's any more — let go of after a long quiet, in
     * the queue, not at every start (owner, 2026-11-19: "nothing is to be run at a start just because it is a start").
     */
    @EventListener
    fun itemsWritten(event: SiteItemWriteEvent) {
        val s = stores.source(event.source) ?: return
        if (UniverseFacet.fandomFacet(s.schema) != null) plan("items")
    }

    private fun plan(reason: String) =
        tasks.plan(LETTING_GO, Instant.now().plus(QUIET), reason) { reads ->
            val gone = letGo(reads)
            if (gone > 0) log.info("{} sites' fandoms of no work let go of", gone)
        }

    internal companion object {
        /** The work of letting go of the unused sites' fandoms. */
        private val LETTING_GO = Task(WholeKind.LET_GO_UNUSED_FANDOMS)

        /** The quiet after the last works written: a crawl's pages written at once, the fandoms read once after. */
        private val QUIET: Duration = Duration.ofMinutes(10)
    }

    /** Every unused site's fandom let go of — with its universe, or alone —, read whole by what [reads]; how many. */
    fun letGo(reads: WholeReads): Int =
        stores.withUniverses().firstOrNull()?.universes?.fandoms?.let { letGo(reads, it) } ?: 0

    private fun letGo(reads: WholeReads, fandoms: FandomRepository): Int {
        val sources = stores.withUniverses().flatMap { it.sources }
        val bindings = fandoms.sites.bindings(reads)
        val seen = Seen.of(reads, sources, bindings.keys)
        seen.unbound.forEach { (source, keys) -> left.ask(source, keys) }
        val byUniverse = bindings.entries.groupBy({ it.value }, { it.key })
        val kept = said(reads, fandoms) + answered(reads, sources) + fandoms.entries.every(reads).keys
        val alone = byUniverse.filter { (id, refs) ->
            id !in kept && refs.all { it in seen.unused } && seen.oneFandom(refs)
        }
        val twins = byUniverse.values.flatMap { refs -> refs.filter { seen.twin(it, refs) } }
        if (alone.isEmpty() && twins.isEmpty()) return 0
        fandoms.transaction { f ->
            alone.forEach { (id, refs) ->
                refs.forEach(f.sites::unbind)
                f.drop(id)
            }
            twins.forEach(f.sites::unbind)
        }
        log.info("Sites' fandoms no work has gone with their universes: {}; gone alone, of a twin: {}", alone, twins)
        return alone.values.sumOf { it.size } + twins.size
    }

    /**
     * Of the sites' fandoms bound, those no work has, and the name each is shown by, alike of any case; of every
     * source, the fandoms works have that are bound to none.
     */
    private class Seen(
        val unused: Set<SiteFandomRef>,
        private val names: Map<SiteFandomRef, String>,
        val unbound: Map<String, Set<String>>,
    ) {
        /** Whether [refs] are one fandom seen: of one site, of one name. */
        fun oneFandom(refs: List<SiteFandomRef>): Boolean = refs.map { it.source to names[it] }.distinct().size == 1

        /** Whether [ref], of no works, has a fandom of its site of its name among [refs] that works have. */
        fun twin(ref: SiteFandomRef, refs: List<SiteFandomRef>): Boolean =
            ref in unused && refs.any { it !in unused && it.source == ref.source && names[it] == names[ref] }

        companion object {
            fun of(reads: WholeReads, sources: List<SourceStore>, refs: Collection<SiteFandomRef>): Seen {
                val unused = HashSet<SiteFandomRef>()
                val names = HashMap<SiteFandomRef, String>()
                val unbound = HashMap<String, Set<String>>()
                sources.forEach { s ->
                    val facet = UniverseFacet.fandomFacet(s.schema) ?: return@forEach
                    val uses = s.items.valueUses(reads, facet)
                    val named = s.items.facetNames(reads, facet)
                    val own = refs.filter { it.source == s.id }
                    // The prefix of the keys of the fandoms the site gave by their names alone
                    val byName = s.schema.facets.firstOrNull { it.key == facet }?.byName
                    own.forEach { ref ->
                        if ((uses[ref.key] ?: 0) == 0) unused += ref
                        // A key no work names any more: of a value the site gave by its name alone ("name:Vampire
                        // Holmes" of a dump of ficbook), the name after its prefix — the twin of the key the site's
                        // pages give the works now
                        val name = named[ref.key] ?: byName?.let(ref.key::removePrefix) ?: ref.key
                        names[ref] = name.trim().lowercase()
                    }
                    val bound = own.mapTo(HashSet()) { it.key }
                    val none = uses.filter { (key, works) -> works > 0 && key !in bound }.keys
                    if (none.isNotEmpty()) unbound[s.id] = none
                }
                return Seen(unused, names, unbound)
            }
        }
    }

    /** The universes the user named, put under or above another, told apart, or read the characters of. */
    private fun said(reads: WholeReads, fandoms: FandomRepository): Set<Long> =
        fandoms.every(reads).filter { it.name != null || it.characters }.map { it.id }.toSet() +
            fandoms.relations.parents(reads).flatMap { (child, parents) -> parents + child } +
            fandoms.relations.distinct(reads).flatMap { listOf(it.first, it.second) }

    /** The universes a work was answered with — ✓, ✕ or "not clear" —, of every source. */
    private fun answered(reads: WholeReads, sources: List<SourceStore>): Set<Long> =
        sources.flatMapTo(HashSet()) { s ->
            s.corrections
                .allFacets(reads)
                .filter { it.facet == UniverseFacet.KEY }
                .mapNotNull { FandomRepository.idOf(it.key) } +
                s.unknowns.ofFacet(UniverseFacet.KEY).mapNotNull { FandomRepository.idOf(it.key) }
        }
}
