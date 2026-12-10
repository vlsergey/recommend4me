package io.github.vlsergey.recommend4me.universe

/**
 * THE PAGES IN THEIR CATALOGUES OF THE VALUES OF THE FIELDS OF THE UNIVERSES, as "…" links every candidate it offers to
 * the page telling what it is: a universe to the page of the first entry it is bound to, a character to the one of the
 * entry it goes by.
 */
object CataloguePages {
    /**
     * The page in its catalogue of every one of the values [keys] of the [facet] — of a universe, of the first entry it
     * is bound to; of a character, of the entry it goes by —: value to address; none of another facet. Read by their
     * keys alone: their entries, the pages of those, the characters' own.
     */
    fun pages(universes: UniverseRepository, facet: String, keys: Collection<String>): Map<String, String> =
        when (facet) {
            in UniverseFacet.CHARACTER_FACETS -> universes.characterPages.of(keys)
            UniverseFacet.KEY -> universePages(universes, keys)
            else -> emptyMap()
        }

    /** The page of every universe of [keys] in its catalogue, of the first entry it is bound to. */
    private fun universePages(universes: UniverseRepository, keys: Collection<String>): Map<String, String> {
        val ids = keys.mapNotNull(FandomRepository::idOf)
        val entriesOf = ids.associateWith { universes.fandoms.entries.of(it) }
        val kept =
            universes.storedOf(keys = entriesOf.values.flatten().distinct()).associateBy {
                UniverseKey(it.catalogue, it.id)
            }
        return entriesOf
            .mapNotNull { (id, entries) ->
                entries.firstNotNullOfOrNull { kept[it] }?.let { FandomRepository.value(id) to it.url }
            }
            .toMap()
    }
}
