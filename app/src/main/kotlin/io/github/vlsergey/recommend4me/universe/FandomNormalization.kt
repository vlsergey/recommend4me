package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.item.NameKey
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FandomNormalization::class.java)

/**
 * EVERY SITE'S FANDOM IS BOUND TO A NORMALIZED FANDOM ([FandomRepository]). A site's fandom seen first is bound to the
 * normalized fandom its site says it is one with — a synonym of a fandom bound, or one whose synonyms are bound to
 * exactly one — else to the normalized fandom the sites' fandoms of its name are bound to — "Гарри Поттер" of one site
 * and of another one universe — when there is exactly one such; else to a new normalized fandom of its own. What its
 * site told of it besides is done then ([SiteFandomBindingChangeEvent]). From then on the user binds it: merges
 * fandoms, takes one out.
 *
 * What a fandom without a name of the user's or of an entry is shown by is worked out here too
 * ([FandomRepository.calculatedName]): the name of its sites' fandom of the most works.
 */
@Component
class FandomNormalization(
    private val stores: Stores,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
) {

    // What the last run of the application left undone of it: planned again by the queue at its start, of the fandoms
    // the queue kept
    init {
        tasks.resumption.resumes(KeyedKind.RENAME_FANDOMS) { _, reason -> planRename(reason) }
    }

    /** Every source of every type with universes that has the site's fandoms, with the key of that facet. */
    private fun sites(): List<Pair<SourceStore, String>> =
        stores.types
            .filter { it.type.universes }
            .flatMap { it.sources }
            .mapNotNull { s -> UniverseFacet.fandomFacet(s.schema)?.let { s to it } }

    private fun fandoms(): FandomRepository? = stores.types.firstOrNull { it.type.universes }?.universes?.fandoms

    /**
     * The name its site gives the site's fandom [site], as a universe of it alone is named
     * ([FandomRepository.calculatedName]) — its key of a fandom the site names not; none of a source with no fandoms.
     */
    fun nameOf(site: SiteFandomRef): String? =
        sites()
            .firstOrNull { it.first.id == site.source }
            ?.let { (s, facet) -> (s.items.facetNames(facet, listOf(site.key))[site.key] ?: site.key).trim() }

    /**
     * The site's fandoms of the works [event] names bound at once, before anything reads the works: a work captured is
     * read with its universes.
     */
    @Order(FIRST)
    @EventListener
    fun itemsChanged(event: SiteItemWriteEvent) {
        val keys =
            sites()
                .firstOrNull { it.first.id == event.source }
                ?.let { (source, facet) -> source.items.facetsOf(event.ids).values.flatMap { it[facet].orEmpty() } }
                .orEmpty()
                .toSet()
        if (keys.isEmpty()) return
        bindOf(event.source, keys)
    }

    /**
     * The site's fandoms [keys] of the [source] bound, the ones not bound yet, and what follows told: the names of the
     * fandoms bound to alone worked out again — of every fandom, a batch of a dump's import a pass over every value of
     * every site, slower with every work it added (user, 2026-11-17) —, the bindings changed. Nothing of a source with
     * no fandoms.
     */
    private fun bindOf(source: String, keys: Set<String>) {
        val fandoms = fandoms() ?: return
        val site = sites().firstOrNull { it.first.id == source } ?: return
        val (touched, bound) = bind(fandoms, sites(), site, keys)
        if (touched.isNotEmpty()) renameLater(touched)
        bound.groupBy({ it.source }, { it.key }).forEach { (source, of) ->
            events.publishEvent(SiteFandomBindingChangeEvent(source, of.toSet()))
        }
    }

    /**
     * The names of the fandoms [ids] worked out again in the queue of the computations: counting the works of their
     * sites' fandoms reads every work of a large one — seconds of a fandom of a hundred thousand works — which no
     * request waits for (user, 2026-11-17: a merging of universes took 15 s). The fandoms are dated as their sites'
     * fandoms changed, and wait to be named by that date (owner, 2026-12-15: "task arguments are not allowed").
     */
    fun renameLater(ids: Collection<Long>) {
        fandoms()?.naming?.sitesChanged(ids, Instant.now()) ?: return
        planRename("universes")
    }

    /** The names of the fandoms waiting worked out again, a [PORTION] a turn, planned for the [reason]. */
    private fun planRename(reason: String) =
        tasks.plan(RENAME, Instant.now(), reason) {
            val fandoms = fandoms()
            if (fandoms != null) {
                val at = Instant.now()
                val ids = fandoms.naming.namingWaits(PORTION)
                rename(fandoms, sites(), ids)
                fandoms.naming.named(ids, at)
                if (ids.size == PORTION) tasks.again("portion")
            }
        }

    /**
     * The site's fandoms [keys] of the [source] — the source and its facet of fandoms — bound, the ones not bound yet;
     * the normalized fandoms they were bound to, and those sites' fandoms. Read by their keys alone: their bindings,
     * names and synonyms, the fandoms of every site named alike ([NameKey]) — never every binding or name of every site
     * at a work written. One at a time: two at once would make two fandoms of one name.
     */
    @Synchronized
    private fun bind(
        fandoms: FandomRepository,
        sites: List<Pair<SourceStore, String>>,
        source: Pair<SourceStore, String>,
        keys: Set<String>,
    ): Pair<Set<Long>, List<SiteFandomRef>> {
        val (s, facet) = source
        val bound = fandoms.sites.bindingsOf(s.id, keys)
        val fresh = keys.filter { it !in bound }
        if (fresh.isEmpty()) return emptySet<Long>() to emptyList()
        val names = s.items.facetNames(facet, fresh)
        val written = fresh.associateWith { (names[it] ?: it).trim() }
        val byName = byName(fandoms, sites, written.values.distinct())
        val now = Instant.now()
        val made = HashSet<Long>()
        val said = SaidOne(s, facet, fresh, fandoms)
        fresh.forEach { key ->
            val name = NameKey.of(written.getValue(key))
            val id =
                said.universeOf(key)
                    ?: byName[name]?.singleOrNull()
                    ?: fandoms.create(now, calculatedName = written.getValue(key)).also {
                        byName.getOrPut(name) { HashSet() } += it
                    }
            fandoms.sites.bind(SiteFandomRef(s.id, key), id, now)
            made += id
        }
        log.info("{} fandoms of the sites bound to {} normalized fandoms", fresh.size, made.size)
        return made to fresh.map { SiteFandomRef(s.id, it) }
    }

    /**
     * The normalized fandoms every one of the [names] is bound to, of every site — its fandoms named alike ([NameKey]),
     * and a key that is the name itself, of no name of its own —, by the name's key.
     */
    private fun byName(
        fandoms: FandomRepository,
        sites: List<Pair<SourceStore, String>>,
        names: List<String>,
    ): HashMap<String, MutableSet<Long>> {
        val out = HashMap<String, MutableSet<Long>>()
        sites.forEach { (s, facet) ->
            val named = s.items.keysNamedAlike(facet, names)
            val alike = names.associateWith { named[it].orEmpty() + it }
            val bound = fandoms.sites.bindingsOf(s.id, alike.values.flatten().toSet())
            alike.forEach { (name, keys) ->
                val of = keys.mapNotNull(bound::get)
                if (of.isNotEmpty()) out.getOrPut(NameKey.of(name)) { HashSet() } += of
            }
        }
        return out
    }

    /**
     * What the site of [s] says its fandoms [keys] are one with — of its facet [facet] — read for them at once: a
     * synonym of a fandom bound is of its universe, a fandom whose synonyms are bound to exactly one universe of it.
     */
    private class SaidOne(s: SourceStore, facet: String, keys: Collection<String>, fandoms: FandomRepository) {
        private val synonymOf = s.items.synonymsOf(facet, keys)
        private val synonyms = s.items.synonymsFor(facet, keys)
        private val bound = fandoms.sites.bindingsOf(s.id, synonymOf.values + synonyms.values.flatten())

        fun universeOf(key: String): Long? =
            synonymOf[key]?.let(bound::get) ?: synonyms[key].orEmpty().mapNotNull(bound::get).distinct().singleOrNull()
    }

    /**
     * The name every fandom of [wanted] is shown by without a name of the user's or of an entry, worked out again: of
     * its sites' fandoms, the name of the one of the most works; of the same, by the alphabet. Read by their keys: the
     * fandoms' own rows and sites' fandoms, their names and works.
     */
    private fun rename(fandoms: FandomRepository, sites: List<Pair<SourceStore, String>>, wanted: Collection<Long>) {
        val bound = wanted.flatMap { id -> fandoms.sites.sitesOf(id).map { it to id } }
        // Of every fandom, its sites' fandoms' names with their works: the most works first, of as many by the alphabet
        val named = HashMap<Long, MutableList<Pair<String, Int>>>()
        sites.forEach { (s, f) ->
            val own = bound.filter { it.first.source == s.id }
            val keys = own.map { it.first.key }
            val names = s.items.facetNames(f, keys)
            val uses = s.items.valueUsesOf(f, keys)
            own.forEach { (ref, id) ->
                named.getOrPut(id) { ArrayList() } += (names[ref.key] ?: ref.key).trim() to (uses[ref.key] ?: 0)
            }
        }
        val best = named.mapValues { (_, of) ->
            of.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).first().first
        }
        fandoms.rowsOf(wanted).values.forEach { row ->
            val name = best[row.id]
            if (name != row.calculatedName) fandoms.calculatedName(row.id, name)
        }
    }

    companion object {
        /** Before every other listener of the works: their sites' fandoms are bound before anything reads them. */
        const val FIRST = -100

        /** The names of fandoms worked out again ([renameLater]). */
        private val RENAME = Task(KeyedKind.RENAME_FANDOMS)

        /** The fandoms a turn of the naming takes. */
        const val PORTION = 1000
    }
}
