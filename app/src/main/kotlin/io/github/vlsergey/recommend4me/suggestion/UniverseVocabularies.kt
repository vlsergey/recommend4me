package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CharactersRead
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import org.springframework.stereotype.Component

/**
 * THE DICTIONARIES OF THE FACETS OF THE UNIVERSES — the kinds, the universes, the main and the secondary characters,
 * the pairings: the values every work may have, their names and groups, the works' own word on them. The universes' own
 * here; the characters' of [CharacterVocabulary], the pairings' of [PairingVocabulary].
 */
@Component
internal class UniverseVocabularies(private val stores: Stores) {
    /**
     * The vocabulary of a facet of the universes of the works [ids]: what depends on the works read of them alone —
     * their universes, the characters of their other facet, their pairs — not of every work: of a work of a large
     * universe the chances of thousands of characters each. The values the model gave of the facets before it are
     * [made] in the chain; the dictionary's characters of [characters], every universe read once for the operation.
     */
    fun of(
        store: SourceStore,
        facet: FacetDef,
        ids: Collection<Long>,
        made: WorkChances,
        characters: CharactersRead,
        answers: Answers,
        site: Map<Long, Map<String, List<String>>>? = null,
    ): Vocabulary? {
        val type = stores.typeOf(store.id)
        if (!type.type.universes) return null
        return when (facet.key) {
            // The kinds, the universes, the characters and the pairings are named by the dictionary, whatever the
            // source ([UniverseNames])
            UniverseFacets.KIND -> Vocabulary(UniverseFacet.KINDS, null)
            // Every universe of the dictionary, linked to a work or not yet — to a work not known to have none
            UniverseFacets.UNIVERSE -> universes(store, ids, answers, site)
            // The main characters and the secondary ones alike, each without what the other has
            UniverseFacets.CHARACTERS,
            UniverseFacets.SECONDARY_CHARACTERS ->
                CharacterVocabulary.of(type, facet.key, ids, made, characters, answers)
            UniverseFacets.PAIRINGS -> PairingVocabulary.of(store, type, made, characters, answers)
            else -> null
        }
    }

    /**
     * Whether the value side of the [facet] is made of the works read: of the characters, those they were named with;
     * of the pairings, their pairs of characters.
     */
    fun ofWorks(facet: FacetDef): Boolean = facet.key in OF_WORKS

    /**
     * The value side of the dictionary of a facet of the universes, of a pass over every work ([ValueSide]): every
     * value it knows with the text of its name, the names it goes by, its groups — nothing of a work; of the universes
     * none, the values the works were named with alone; of the characters those the works were named with, of the
     * universes the operation read already ([counted]: what the walk over every work tells); of the pairings, every
     * pair of characters any work may have, of the walk over every work. Null of any other facet.
     */
    fun valueSide(
        reads: WholeReads,
        store: SourceStore,
        facet: FacetDef,
        characters: CharactersRead,
        counted: ValueCount,
    ): Vocabulary? {
        val type = stores.typeOf(store.id)
        if (!type.type.universes) return null
        return when (facet.key) {
            UniverseFacets.KIND -> Vocabulary(UniverseFacet.KINDS, null)
            // The universes the works were named with alone — the user's, the sites', by a tag —, no universe of the
            // dictionary no work was named with nor the names it goes by (owner, 2026-12-01: "guessing the universes
            // named before is enough, and the fast assignment of the universes by a tag")
            UniverseFacets.UNIVERSE -> Vocabulary(emptyMap(), allowed = null)
            UniverseFacets.CHARACTERS,
            UniverseFacets.SECONDARY_CHARACTERS -> CharacterVocabulary.sideOf(characters, counted.values)
            UniverseFacets.PAIRINGS -> PairingVocabulary.valueSide(reads, store, type, characters, counted.pairings)
            else -> null
        }
    }

    /**
     * The value side of the [values] alone of a facet of the universes, of what the operation read already: what the
     * values a model was not made of are scored by ([KeptValues]) — no dictionary read whole. Null of a facet of none.
     */
    fun sideOf(store: SourceStore, facet: FacetDef, characters: CharactersRead, values: Set<String>): Vocabulary? {
        if (!stores.typeOf(store.id).type.universes) return null
        return when (facet.key) {
            UniverseFacets.KIND -> Vocabulary(UniverseFacet.KINDS, null)
            UniverseFacets.UNIVERSE -> Vocabulary(store.names(facet.key, values), null)
            UniverseFacets.CHARACTERS,
            UniverseFacets.SECONDARY_CHARACTERS -> CharacterVocabulary.sideOf(characters, values)
            UniverseFacets.PAIRINGS -> PairingVocabulary.sideOf(store, characters, values)
            else -> null
        }
    }

    /** The vocabulary of the universes: every universe of the dictionary, but none of a work of no universe. */
    private fun universes(
        store: SourceStore,
        ids: Collection<Long>,
        answers: Answers,
        site: Map<Long, Map<String, List<String>>>?,
    ): Vocabulary {
        val kinds = kindsOf(store, ids, answers, site)
        // Realism, an alternative history and an original work: our world, ours changed, or a world of its own
        fun original(id: Long) =
            kinds[id].orEmpty().let { it.isNotEmpty() && it.all { k -> k in UniverseFacets.UNIVERSELESS } }
        // NO NAME OF IT LOOKED FOR IN THE WORK'S WORDS (user, 2026-10-16): the universe is told by the
        // work's texts, its tags and its other values; the names below are what the fitting learns from.
        // Of the works read, the universes' keys alone: not every universe's characters read to count them
        // Of the works read, the model's own values the candidates — every universe it knows, scored, the likeliest
        // shown: no dictionary read (owner, 2026-11-19: "take the likeliest, and of them the allowed")
        return Vocabulary(emptyMap(), allowed = { id -> if (original(id)) emptySet() else null })
    }

    /**
     * The kinds of the works [ids], the site's — of their values read already when they are ([site]) — with the user's
     * answers over them.
     */
    private fun kindsOf(
        store: SourceStore,
        ids: Collection<Long>,
        answers: Answers,
        site: Map<Long, Map<String, List<String>>>?,
    ): Map<Long, List<String>> {
        val kinds = HashMap<Long, List<String>>()
        (site ?: store.items.facetsOf(ids)).forEach { (id, facets) ->
            facets[UniverseFacets.KIND]?.let { kinds[id] = it }
        }
        answers.all
            .filter { it.facet == UniverseFacets.KIND }
            .groupBy { it.itemId }
            .forEach { (id, own) ->
                kinds[id] =
                    Corrected.facets(mapOf(UniverseFacets.KIND to kinds[id].orEmpty()), own)[UniverseFacets.KIND]
                        .orEmpty()
            }
        return kinds
    }

    private companion object {
        /** The facets whose value side is made of the works read ([ofWorks]). */
        private val OF_WORKS =
            setOf(UniverseFacets.CHARACTERS, UniverseFacets.SECONDARY_CHARACTERS, UniverseFacets.PAIRINGS)
    }
}
