package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.NamedValues
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(UnnamedAccounts::class.java)

/**
 * AN ACCOUNT OF A SITE OF NO NAME IS THE ACCOUNT THE SITE GAVE BY THE NAME OF ITS LIKELY AUTHOR (owner, 2026-11-30:
 * "every normalized author that has a profile on ficbook with an id but no name, at 90% or more sure of being one with
 * another normalized author of the same name — as on another site — on ficbook with no id: merge the profile of ficbook
 * into one"). A page of another site lists an author's account of a site by its key alone — no page of that site read
 * named it —, while a dump of the site gave the works of an author by the name alone ([io.github.vlsergey.recommend4me
 * .source.FacetDef.byName]: "name:Stroll"), the name the first author has on the other site: the two normalized
 * authors, at least [LIKELY] one person by the model of the authors' pairs ([AuthorChances]), are merged
 * ([MergedBy.Name]), the key named so in the site's dictionary, and the works of the name keyed by it in the queue
 * ([NamedValues]): one account of the site. Never of an author of two accounts of no name on the site, nor of a name
 * two such authors could be, nor of two told apart or said partly one.
 */
@Component
class UnnamedAccounts(private val namedValues: NamedValues) {

    /**
     * The authors of the [type] merged so of the [pairs] the search found, their chances by its model; how many. The
     * bindings and the names of every source read whole ([reads]): a search's.
     */
    internal fun merge(reads: WholeReads, type: TypeStore, pairs: List<AuthorCandidate>): List<UnnamedMerge> {
        val likely = pairs.filter { it.partly == null && (it.chance ?: 0.0) >= LIKELY }
        if (likely.isEmpty()) return emptyList()
        val names = namesOnSites(reads, type)
        return type.sources.flatMap { s -> merged(reads, type, s, likely, names) }
    }

    /** Of the [likely] pairs, those of an account of no name of the site [s] and its name given alone, merged. */
    private fun merged(
        reads: WholeReads,
        type: TypeStore,
        s: SourceStore,
        likely: List<AuthorCandidate>,
        names: Map<Long, Set<Pair<String, String>>>,
    ): List<UnnamedMerge> {
        val facet =
            s.schema.facets.firstOrNull { it.role == FacetRole.AUTHOR && it.byName != null } ?: return emptyList()
        val prefix = facet.byName!!
        val bound = s.authors.bindingsOf(reads, s.id)
        val named = s.items.facetNames(reads, facet.key)
        val unnamedOf =
            bound.entries
                .filter { (key, _) -> !key.startsWith(prefix) && key !in named }
                .groupBy({ it.value }, { it.key })
        val byNameOf =
            bound.entries.filter { it.key.startsWith(prefix) }.groupBy({ it.value }, { it.key.removePrefix(prefix) })
        val found = likely.flatMap { c ->
            listOf(c.first to c.second, c.second to c.first).mapNotNull { (x, y) ->
                val key = unnamedOf[x]?.singleOrNull() ?: return@mapNotNull null
                // Of the names the author of the key has on the other sites, one the other was given by alone
                val elsewhere = names[x].orEmpty().filter { it.first != s.id }.map { it.second }.toSet()
                val name = byNameOf[y].orEmpty().singleOrNull { it.trim().lowercase() in elsewhere }
                name?.let { UnnamedMerge(s.id, x, y, key, it.trim(), c.chance ?: 0.0) }
            }
        }
        // Of one author either way alone: an author found twice, or both an author of a key and one of a name, waits
        val once = found.flatMap { listOf(it.into, it.from) }.groupingBy { it }.eachCount()
        val sure = found.filter { once[it.into] == 1 && once[it.from] == 1 }
        val now = Instant.now()
        sure.forEach { m ->
            s.authors.merge(m.from, m.into, now, MergedBy.Name)
            type.authorListing.merged(m.from, m.into)
            s.items.nameFacetValues(facet.key, mapOf(m.key to m.name))
            log.info(
                "{}: «{}» of no name is «{}» given by the name alone, one person by {}",
                s.id,
                m.key,
                m.name,
                m.chance,
            )
        }
        namedValues.named(s.id, facet.key, sure.map { it.key })
        log.info(
            "{}: {} accounts of no name named by their likely authors, {} found of several",
            s.id,
            sure.size,
            found.size - sure.size,
        )
        return sure
    }

    /** Of every author, the names of their accounts with the sites, lowercase: of a key given by a name, that name. */
    private fun namesOnSites(reads: WholeReads, type: TypeStore): Map<Long, Set<Pair<String, String>>> {
        val out = HashMap<Long, MutableSet<Pair<String, String>>>()
        type.sources.forEach { s ->
            val facet = s.schema.facets.firstOrNull { it.role == FacetRole.AUTHOR } ?: return@forEach
            val bound = s.authors.bindingsOf(reads, s.id)
            val named = s.items.facetNames(reads, facet.key)
            bound.forEach { (key, id) ->
                val name = named[key] ?: facet.byName?.let { p -> key.takeIf { it.startsWith(p) }?.removePrefix(p) }
                if (name != null) out.getOrPut(id) { HashSet() } += s.id to name.trim().lowercase()
            }
        }
        return out
    }

    companion object {
        /**
         * The chance of one person two authors are merged so of at least (owner, 2026-11-30: "at 90% or more sure").
         */
        const val LIKELY = 0.9
    }
}

/**
 * An account of no name of the site [source] — [key] of the author [into] — and the author [from] of the site's account
 * given by the name [name] alone, merged into it: one person by the [chance].
 */
internal class UnnamedMerge(
    val source: String,
    val into: Long,
    val from: Long,
    val key: String,
    val name: String,
    val chance: Double,
)
