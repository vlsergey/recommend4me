package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.item.ValueSearch
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagFilter
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniverseRepository
import io.github.vlsergey.recommend4me.worklist.ListCounts
import io.github.vlsergey.recommend4me.worklist.ListIndex
import org.springframework.http.HttpStatus

/**
 * A value of a facet with its name and how many items have it, the user's corrections counted; [nameKey] — of a value
 * of the application's own, the key of the words it is shown by ([SourceStore.nameKey]).
 */
data class FacetValueUse(val key: String, val name: String, val items: Int, val nameKey: String?)

/**
 * The values of a facet of a source, as the user picks one to add: the site's and the ones the user made up, with how
 * many items have each — read by their keys: the most used ones, or those found by a piece of their names
 * ([ValueSearch]), never every value of the facet.
 */
object FacetValues {

    /**
     * The values of the [facet] of the source's works that are pairings of any of the characters [pieces], as the
     * [index] of the list of its type holds them: a pairing is a value of the works' layer — drafted, answered, the
     * model's kept —, none of a site's own page.
     */
    private fun pairingsOf(store: SourceStore, index: ListIndex, facet: String, pieces: Collection<String>) =
        ListCounts.keysHolding(index, filterId(store, store.schema.facet(facet)!!), pieces)

    /**
     * At most [wanted] values of the [facet] of the source — of the dictionary of [universes], of a type that has them
     * —: of a [piece] typed, those whose name or key — or another of their names — holds it ([ValueSearch]), of a
     * pairing those the works of the [index] of the list have, one whose name begins with it first; of none, the most
     * used. Each with how many items have it, the user's answers counted.
     */
    fun of(
        store: SourceStore,
        universes: UniverseRepository?,
        index: ListIndex,
        facet: String,
        piece: String,
        wanted: Int,
    ): List<FacetValueUse> {
        val keys =
            if (piece.isEmpty()) store.items.valuesByUses(facet, 0, wanted).map { it.first }
            else ValueSearch.keysOf(store, universes, facet, piece) { pairingsOf(store, index, facet, it) }
        // Every value found kept: one found by another of its names — a synonym, an alias, a pairing by a character's
        // name — shown by its own, which need not hold what was typed
        val typed = piece.lowercase()
        return used(store, facet, keys)
            // A value beginning with what was typed before one only holding it
            .sortedWith(
                compareBy<FacetValueUse> { if (it.name.lowercase().startsWith(typed)) 0 else 1 }
                    .thenByDescending { it.items }
                    .thenBy { it.name.lowercase() }
            )
            .take(wanted)
    }

    /** The values [keys] of the [facet] with their names and how many items have each, the user's answers counted. */
    private fun used(store: SourceStore, facet: String, keys: Collection<String>): List<FacetValueUse> {
        // The values of the facet's kind alone: of a facet of tags the normalized tags, a key of a site's tag is of
        // the time before them
        val values = keys.mapNotNull { store.kinds.read(facet, it) }
        if (values.isEmpty()) return emptyList()
        val asked = values.map { it.text }
        val uses = HashMap(store.items.valueUsesOf(facet, asked))
        val names = HashMap(store.names(facet, asked))
        store.corrections.onValues.facetsWith(facet, values).forEach { c ->
            uses.merge(c.key.text, if (c.added) 1 else -1, Int::plus)
            c.name?.let { names.putIfAbsent(c.key.text, it) }
        }
        // A value named but on no item yet — a universe of the dictionary — is a value all the same
        asked.forEach { if (it in names) uses.putIfAbsent(it, 0) }
        return uses.map { (key, n) ->
            FacetValueUse(key, names[key] ?: key, n.coerceAtLeast(0), store.nameKey(facet, key))
        }
    }

    /**
     * The key of a value the user names: a value of the facet with that name or key, any case — or a new one, its name
     * in lower case; of a facet of tags, none: a tag is named by [tagOfName]. Of a facet of the dictionary's entries
     * alone ([ENTRIES_ONLY]), an entry of that name, or a refusal: a name made up is a value no dictionary knows. The
     * values of the name found by it ([ValueSearch]) — of a pairing, among those the works of the [index] of the list
     * have —, not every value read.
     */
    fun keyOf(
        store: SourceStore,
        universes: UniverseRepository?,
        index: ListIndex,
        facet: String,
        name: String,
    ): String {
        val wanted = name.trim().lowercase()
        val found = ValueSearch.keysOf(store, universes, facet, name.trim()) { pairingsOf(store, index, facet, it) }
        val known =
            used(store, facet, found + wanted)
                .filter { facet !in ENTRIES_ONLY || ofDictionary(facet, it.key) }
                .firstOrNull { it.name.lowercase() == wanted || it.key.lowercase() == wanted }
                ?.key
        if (known == null && facet in ENTRIES_ONLY) {
            throw Refusal.NOT_IN_DICTIONARY.refuse(
                HttpStatus.BAD_REQUEST,
                "'$name' is no entry of the dictionary for '$facet'",
                "value" to name.trim(),
            )
        }
        return known ?: wanted
    }

    /**
     * The tag of the [facet] of tags the user names: a tag of that name, any case — or a new normalized tag of that
     * name.
     */
    fun tagOfName(store: SourceStore, facet: String, name: String): Long {
        val wanted = name.trim().lowercase()
        val found = store.tags.list.ids(TagFilter(name.trim()))
        val names = store.names(facet, found.map(TagRepository::key))
        return found.firstOrNull { names[TagRepository.key(it)]?.trim()?.lowercase() == wanted }
            ?: store.tags.create(name.trim())
    }

    /**
     * The facets whose values are entries of the dictionary alone — a universe (a normalized fandom, by its id), a pair
     * of characters of the catalogue ("pair:wikidata:Q1|wikidata:Q2"): chosen, never made of a name typed.
     */
    private val ENTRIES_ONLY = setOf(UniverseFacets.UNIVERSE, UniverseFacets.PAIRINGS)

    /** Whether [key] of a facet of [ENTRIES_ONLY] is a value of the dictionary, not a name the user made up before. */
    private fun ofDictionary(facet: String, key: String): Boolean =
        if (facet == UniverseFacets.UNIVERSE) FandomRepository.idOf(key) != null else ':' in key
}
