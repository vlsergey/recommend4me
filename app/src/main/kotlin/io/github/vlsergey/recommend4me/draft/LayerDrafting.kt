package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.universe.CatalogueLookup
import io.github.vlsergey.recommend4me.universe.CharacterDraft
import io.github.vlsergey.recommend4me.universe.CharacterMains
import io.github.vlsergey.recommend4me.universe.LayerDraft
import io.github.vlsergey.recommend4me.universe.UniverseDraft
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets

/**
 * THE DRAFTS OF THE LAYER OF A FEW WORKS, MADE WHERE THEY ARE READ — never kept (2026-11-23: the index of the list
 * holds what they made): of every work of a source that asks the catalogue for statements
 * ([Source.catalogueProperties][io.github.vlsergey.recommend4me.source.Source.catalogueProperties]), what the source
 * drafts of it from its values on the site through the dictionary
 * ([Source.draft][io.github.vlsergey.recommend4me.source.Source.draft]) — and the universe of every character drafted
 * that is in one universe of the dictionary alone; and of every work of a source with fandoms not said by its site to
 * be of no universe, the universe every fandom of it is bound to and every universe above it. The dictionary is read by
 * the keys the works have and the statements the source asks ([DraftDictionary]), never whole.
 */
internal object LayerDrafting {

    /** Of the works whose site's values are [site] (item to facet to keys), by their ids, their drafts of the layer. */
    fun of(store: SourceStore, site: Map<Long, Map<String, List<String>>>): Map<Long, List<LayerDraft>> {
        val dictionary = store.draftDictionary
        val fandom = UniverseFacet.fandomFacet(store.schema)
        // A source of no fandoms that asks the catalogue nothing drafts nothing
        val drafts = fandom != null || store.source.catalogueProperties.isNotEmpty()
        if (dictionary == null || site.isEmpty() || !drafts) return emptyMap()
        // The names of the values as written, of every facet of the works at once
        val keys = HashMap<String, HashSet<String>>()
        site.values.forEach { of -> of.forEach { (facet, values) -> keys.getOrPut(facet) { HashSet() } += values } }
        val names = keys.mapValues { (facet, values) -> store.items.facetNames(facet, values) }
        val values = site.mapValues { (_, of) ->
            of.mapValues { (facet, list) -> list.map { FacetValue(it, names[facet]?.get(it)) } }
        }
        val universes = fandom?.let { dictionary.universesOfSites(store.id, keys[it].orEmpty()) }.orEmpty()
        val catalogue = ofCatalogue(store, dictionary, values)
        val made =
            counted(
                dictionary,
                values.mapValues { (id, own) ->
                    (catalogue[id].orEmpty() + ofFandoms(fandom, own, universes)).distinct()
                },
            )
        val characters =
            dictionary.universesOfCharacters(
                made.values
                    .flatten()
                    .filterIsInstance<CharacterDraft>()
                    .filter { it.facet == UniverseFacets.CHARACTERS }
                    .map { it.key }
                    .distinct()
            )
        return made.mapValues { (_, drafts) -> withUniverses(drafts, characters) }.filterValues { it.isNotEmpty() }
    }

    /**
     * The [drafts] of every work as the values they count as: a character of an entry merged into another as that one,
     * a pairing of one as the pairing of the main ones (#158, [CharacterMains]).
     */
    private fun counted(dictionary: DraftDictionary, drafts: Map<Long, List<LayerDraft>>): Map<Long, List<LayerDraft>> {
        val mains =
            drafts.values.flatten().filterIsInstance<CharacterDraft>().groupBy({ it.facet }, { it.key }).mapValues {
                (facet, keys) ->
                dictionary.mains.of(facet, keys)
            }
        if (mains.values.all { it.isEmpty() }) return drafts
        return drafts.mapValues { (_, of) ->
            of.map { d ->
                    (d as? CharacterDraft)?.let { c ->
                        mains[c.facet]?.get(c.key)?.let { CharacterDraft(c.facet, it, c.from) }
                    } ?: d
                }
                .distinct()
        }
    }

    /**
     * What the source drafts of every work of [values] through the statements of the catalogue: the source asked till
     * it asks nothing new, what it asked read of the dictionary between — a source may ask of what it was answered.
     */
    private fun ofCatalogue(
        store: SourceStore,
        dictionary: DraftDictionary,
        values: Map<Long, Map<String, List<FacetValue>>>,
    ): Map<Long, List<LayerDraft>> {
        val universes = HashMap<Asked, Set<Long>>()
        val characters = HashMap<Asked, Set<String>>()
        while (true) {
            val lookup = AskedLookup(universes, characters)
            val drafted = values.mapValues { (_, own) -> store.source.draft(own, lookup) }
            if (lookup.fresh.isEmpty()) return drafted
            val (ofCharacters, ofUniverses) = lookup.fresh.partition { it.character }
            val readUniverses = dictionary.universesStating(ofUniverses)
            val readCharacters = dictionary.charactersStating(ofCharacters)
            ofUniverses.forEach { universes[it] = readUniverses[it].orEmpty() }
            ofCharacters.forEach { characters[it] = readCharacters[it].orEmpty() }
        }
    }

    /**
     * The dictionary as the source asks it: the statements of the [universes] and of the [characters] already answered,
     * the rest kept asked.
     */
    private class AskedLookup(
        private val universes: Map<Asked, Set<Long>>,
        private val characters: Map<Asked, Set<String>>,
    ) : CatalogueLookup {
        val fresh = HashSet<Asked>()

        override fun universes(catalogue: String, property: String, value: String) =
            ask(universes, Asked(false, catalogue, property, value.lowercase()))

        override fun characters(catalogue: String, property: String, value: String) =
            ask(characters, Asked(true, catalogue, property, value.lowercase()))

        private fun <T> ask(answered: Map<Asked, Set<T>>, asked: Asked): Set<T> =
            answered[asked] ?: emptySet<T>().also { fresh += asked }
    }

    /**
     * The universes of a work's fandoms on its site ([own] values of the [fandom] facet), by the [universes] of every
     * site's fandom: the universe every one is bound to and every universe above it, named by the fandom. None of a
     * work its site says is of no universe (realism, an alternative history, an original work: the fandom "originals").
     */
    private fun ofFandoms(
        fandom: String?,
        own: Map<String, List<FacetValue>>,
        universes: Map<String, List<Long>>,
    ): List<LayerDraft> {
        val kinds = own[UniverseFacets.KIND].orEmpty().map { it.key }
        val universeless = kinds.isNotEmpty() && kinds.all { it in UniverseFacets.UNIVERSELESS }
        val fandoms = if (fandom == null || universeless) emptyList() else own[fandom].orEmpty()
        return fandoms.flatMap { f ->
            universes[f.key].orEmpty().map { UniverseDraft(it, f.name ?: f.key) }
        }
    }

    /** The [drafts] with the universe of every character drafted that is in one universe alone ([characters]). */
    private fun withUniverses(drafts: List<LayerDraft>, characters: Map<String, Set<Long>>): List<LayerDraft> {
        val universes =
            drafts
                .filterIsInstance<CharacterDraft>()
                .filter { it.facet == UniverseFacets.CHARACTERS }
                .mapNotNull { d -> characters[d.key]?.singleOrNull()?.let { UniverseDraft(it, d.from) } }
        return (drafts + universes).distinct()
    }
}
