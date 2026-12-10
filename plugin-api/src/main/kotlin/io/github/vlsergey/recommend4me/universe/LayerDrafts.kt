package io.github.vlsergey.recommend4me.universe

/**
 * THE DICTIONARY OF UNIVERSES LOOKED UP BY A STATEMENT OF ITS CATALOGUE — the universes and the characters stating a
 * value of a property the plugins asked for
 * ([Source.catalogueProperties][io.github.vlsergey.recommend4me.source.Source.catalogueProperties]): "Hermione Granger"
 * of P8419, the tag of Archive of Our Own. Any case of the value alike; none when nothing states it.
 */
interface CatalogueLookup {
    /**
     * The universes of the dictionary stating [value] of [property] — of themselves or of a work within them —, by the
     * numbers of their normalized fandoms.
     */
    fun universes(catalogue: String, property: String, value: String): Set<Long>

    /**
     * The characters of the dictionary's universes stating [value] of [property], by the layer's keys
     * ("wikidata:Q174009").
     */
    fun characters(catalogue: String, property: String, value: String): Set<String>
}

/**
 * A value of the application's layer a source DRAFTS of a work from the work's own values on the site, as the
 * dictionary matches them — a character the site tags the work with, its pairing, its universe — before the user says
 * anything: the work is given it, marked as drafted; the user's answers override it. [from]: the site's value it was
 * read from, as written.
 */
sealed interface LayerDraft {
    /** The facet of the layer drafted. */
    val facet: String

    val from: String
}

/** A universe drafted ([UniverseFacets.UNIVERSE]), by the number of its normalized fandom. */
data class UniverseDraft(val universe: Long, override val from: String) : LayerDraft {
    override val facet: String
        get() = UniverseFacets.UNIVERSE
}

/**
 * A character or a pairing of characters drafted: of the [facet] [UniverseFacets.CHARACTERS] or
 * [UniverseFacets.PAIRINGS], the layer's [key] of it.
 */
data class CharacterDraft(override val facet: String, val key: String, override val from: String) : LayerDraft
