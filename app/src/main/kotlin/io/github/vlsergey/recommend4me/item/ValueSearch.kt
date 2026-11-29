package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_FACET
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagFilter
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniverseRepository
import org.jooq.Condition
import org.jooq.Field

/**
 * THE VALUES OF A FACET FOUND BY A PIECE OF THEIR NAMES, any case, as the values are named ([SourceStore.names]): of
 * the languages and the kinds of works their own few; of the tags the dictionary's tags of a name holding it; of the
 * universes and the characters the dictionary's; of a pairing those of a character holding it; of any other facet the
 * site's names — and the values the user made up, named by an answer. Chosen in the databases, never every value read
 * and named to find some.
 */
object ValueSearch {

    /**
     * The keys of the values of the [facet] of the source [store] named holding [query] — of the dictionary of
     * [universes], of a type that has them —; [holding] gives the keys of the facet's values holding any of some pieces
     * of keys — of a pairing, its characters.
     */
    fun keysOf(
        store: SourceStore,
        universes: UniverseRepository?,
        facet: String,
        query: String,
        holding: (Collection<String>) -> Set<String>,
    ): Set<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptySet()
        val made = store.corrections.onValues.keysNamedHolding(facet, q)
        val named =
            when {
                StandardLanguages.ofLanguages(facet) -> StandardLanguages.NAMES.holding(q)
                facet == UniverseFacets.KIND -> UniverseFacet.KINDS.holding(q)
                facet in store.tagFacets -> store.tags.list.ids(TagFilter(q)).map(TagRepository::key).toSet()
                universes != null && facet == UniverseFacet.KEY ->
                    universes.search.universesHolding(q).map(FandomRepository::value).toSet()
                universes != null && facet in UniverseFacet.CHARACTER_FACETS -> universes.search.charactersHolding(q)
                universes != null && facet == UniverseFacets.PAIRINGS -> holding(universes.search.charactersHolding(q))
                else -> siteNamed(store, facet, q)
            }
        return named + made
    }

    /** The values of the facet the site names holding [query], or of a key holding it: chosen in its database. */
    fun siteNamed(store: SourceStore, facet: String, query: String): Set<String> =
        store.sourceDsl
            .selectDistinct(FACET_VALUE.VALUE_KEY)
            .from(FACET_VALUE)
            .where(
                FACET_VALUE.FACET.eq(facet),
                FACET_VALUE.NAME.containsIgnoreCase(query).or(FACET_VALUE.VALUE_KEY.containsIgnoreCase(query)),
            )
            .fetchSet { it.value1()!! }

    /**
     * The values of the facet the source's items have that are pairings of any of the characters [pieces]: a character
     * whole, one of the two of the pairing ([pairingOf]) — never a character whose key begins so.
     */
    fun siteKeysHolding(store: SourceStore, facet: String, pieces: Collection<String>): Set<String> =
        if (pieces.isEmpty()) emptySet()
        else
            store.sourceDsl
                .selectDistinct(ITEM_FACET.VALUE_KEY)
                .from(ITEM_FACET)
                .where(
                    ITEM_FACET.FACET.eq(facet),
                    pairingOf(ITEM_FACET.VALUE_KEY, pieces),
                )
                .fetchSet { it.value1()!! }

    /**
     * Whether the value [key] is a pairing of any of the characters [pieces]: "pair:<a>|<b>" of the character first or
     * second, whole.
     */
    fun pairingOf(key: Field<String?>, pieces: Collection<String>): Condition =
        pieces.flatMap { listOf(key.startsWith("pair:$it|"), key.endsWith("|$it")) }.reduce(Condition::or)

    private fun Map<String, String?>.holding(query: String): Set<String> = filter { (key, name) ->
        (name ?: key).contains(query, ignoreCase = true)
    }
        .keys
}
