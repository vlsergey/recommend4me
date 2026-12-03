package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.search.NamesAsked
import io.github.vlsergey.recommend4me.search.SearchProvider
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import java.util.IdentityHashMap

/**
 * The names a work's own words are looked for by: [names] — value to the names it goes by, one map for every work of
 * the same universes — but those of the values [without], the work's own few left out ([NamesAsked.without]). One for
 * every work of the same.
 */
internal class Named(val names: Map<String, List<String>>, val without: Set<String>) {
    /** The names looked for, those left out gone: of one work alone. */
    val whole: Map<String, List<String>>
        get() = if (without.isEmpty()) names else names - without
}

/**
 * THE TEXTS NAMING THE VALUES OF A FACET, each a [NameHint]: every name each value goes by ([names]), and the values a
 * text naming a value is judged among ([among]) — the value and its rivals, the characters of its universes; one
 * collection for every value judged among the same, turned into the task's indices once ([NameHint.among]).
 */
internal class Hints(val names: Map<String, List<String>>, val among: (String) -> Collection<String>)

/**
 * THE VALUES OF EACH ITEM BEYOND THOSE A MODEL WAS MADE OF ([KeptValues]): of each item those it is scored among
 * ([of]), and the value side of some of them ([side]) — their names and groups, of what the operation read already, no
 * dictionary read whole (owner, 2026-11-19: "an attempt to load ALL the values of any dictionary while loading the card
 * of one work must fail").
 */
internal class BeyondModel(val of: (Long) -> Set<String>?, val side: (Set<String>) -> Vocabulary)

/**
 * The values of a facet of the universes besides the items' own, with the text their names are encoded from, and the
 * values each item may be given; null for any other facet.
 */
internal class Vocabulary(
    val values: Map<String, String>,
    /** The values each item may have; null of an item that may have any — of the vocabulary's, of the model's. */
    val allowed: ((Long) -> Set<String>?)?,
    /**
     * The names a work's own words are looked for by in the index ([SearchProvider.mentions]) ([Named]), by the values
     * they name: null for a work not counted. Of the candidates of one work and of the passages naming a value alone:
     * no model reads them.
     */
    val names: ((Long) -> Named?)? = null,
    /**
     * Of the pairings: the [names] are of characters, a value two of them named in one paragraph
     * ([SearchProvider.together]).
     */
    val paired: Boolean = false,
    /** The groupings of the values the task is made of, in its order; none when they fall into no known groups. */
    val groupings: (List<String>) -> List<ValueGrouping> = { emptyList() },
    /**
     * The values the site gives each item as examples of the facet ([FacetDef.examplesFrom]); null for a facet without.
     */
    val examples: ((Long) -> List<String>)? = null,
    /** The texts naming the values a model learns from ([NameHint]); null for a facet whose values are not named. */
    val hints: Hints? = null,
    /**
     * Of each item, the values of its [allowed] it may not have after all ([SuggestionTask.barred]): [allowed] one set
     * for every work of the same universes, this the work's own; null: none.
     */
    val barred: ((Long) -> Set<String>)? = null,
    /**
     * Of each item, the values it is scored among beyond those the model was made of ([KeptValues]): of the pairings,
     * the pairs of its own characters, which no dictionary lists; null: none — a value no work was named with is not
     * guessed (owner, 2026-12-01).
     */
    val beyondModel: BeyondModel? = null,
) {
    /**
     * How often each item's own words name each value, by [names], of the index of the [search] — a call for every map
     * of names shared by works; of the pairings, in how many paragraphs two characters are named together. Null when
     * the values are not counted.
     */
    fun mentions(
        store: SourceStore,
        ids: Collection<Long>,
        typeId: String,
        search: SearchProvider?,
    ): ((Long) -> Map<String, Int>?)? {
        val of = names
        if (of == null || search == null) return null
        val asked = asked(store, ids, of)
        val counted = if (paired) together(store, typeId, search, asked) else byName(store, typeId, search, asked)
        val within = ids.toHashSet()
        // A work counted that names none has none, not an unknown count
        return { id -> if (id !in within || of(id) == null) null else counted[id].orEmpty() }
    }

    /**
     * Every map of names with its works ([of] of each of the works [ids]), asked of the index at once: one reading of
     * it for them all, not a work at a time.
     */
    private fun asked(store: SourceStore, ids: Collection<Long>, of: (Long) -> Named?): List<NamesAsked> {
        val groups = IdentityHashMap<Named, MutableList<Long>>()
        ids.forEach { id -> of(id)?.let { groups.getOrPut(it) { ArrayList() } += id } }
        return groups.map { (named, works) ->
            NamesAsked(
                works.map { ItemKey(store.id, it) },
                named.names,
                named.without,
            )
        }
    }

    /** Of the pairings: in how many paragraphs of each work of the [store] two of its characters are named together. */
    private fun together(
        store: SourceStore,
        typeId: String,
        search: SearchProvider,
        asked: List<NamesAsked>,
    ): Map<Long, Map<String, Int>> {
        val counted = HashMap<Long, Map<String, Int>>()
        search.together(typeId, asked).forEach { byItem ->
            byItem.forEach { (key, pairs) ->
                if (key.source == store.id)
                    counted[key.id] = pairs.mapKeys { (pair, _) -> UniverseFacet.pairing(pair.first, pair.second) }
            }
        }
        return counted
    }

    /** How often each work of the [store] names each value: the counts of its names found, by value. */
    private fun byName(
        store: SourceStore,
        typeId: String,
        search: SearchProvider,
        asked: List<NamesAsked>,
    ): Map<Long, Map<String, Int>> {
        val counted = HashMap<Long, Map<String, Int>>()
        search.mentions(typeId, asked).forEach { byItem ->
            byItem.forEach { (key, found) -> if (key.source == store.id) counted[key.id] = found }
        }
        return counted
    }
}
