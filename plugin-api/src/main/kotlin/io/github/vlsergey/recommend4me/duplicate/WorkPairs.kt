package io.github.vlsergey.recommend4me.duplicate

/**
 * THE FEATURES OF A PAIR OF WORKS, of how alike their layers are ([PairLayers]), as every model of pairs learns of them
 * — the names a model's weights were kept by before the authors' pairs had features of their own, kept so: of every
 * layer how alike the two are and, of a layer one may lack, that both have it ([has]); the title's and the authors'
 * names' shares; one author, fully or in part, by the dictionary; every facet the sites share ([facet]); the two sites
 * ([sites]). How alike the two are as a whole ([PairFeatures.alike]): the mean of the title, the authors' names, the
 * description, the size and the facets' mean, of those both have.
 */
object WorkPairs {
    const val TITLE = "title"

    /** The features of how much of the first's title the second's is, and of the second's the first's. */
    const val TITLE_WITHIN = "titleWithin"
    const val TITLE_HOLDING = "titleHolding"

    /** The features of how alike the names of the two's authors are, letter by letter, and their shares. */
    const val AUTHORS = "authors"
    const val AUTHORS_WITHIN = "authorsWithin"
    const val AUTHORS_HOLDING = "authorsHolding"
    const val DESCRIPTION = "description"
    const val SIZE = "size"

    /** The feature of the dictionary of authors giving the two one author. */
    const val SAME_AUTHOR = "sameAuthor"

    /** The feature of the dictionary giving the two no author in common, but one in part one with the other's. */
    const val PARTLY_SAME_AUTHOR = "partlySameAuthor"

    /**
     * The feature of how alike the titles are by meaning (owner, 2026-11-19: "for every text field both the trigram
     * ones and the vector ones").
     */
    const val TITLE_VECTOR = "titleVector"

    /**
     * The feature of how alike the two are written: the cosine of the shifts of their words' shares from their
     * language's (owner, 2026-12-07) — named apart from the authors' pairs' own feature of their manner.
     */
    const val MANNER = "mannerAlike"

    /** The beginning of the features of the sites. */
    const val SITES = "sites:"

    /** What stands between the two sites of their feature. */
    const val SITES_APART = "|"

    /** The feature of how alike a text is letter by letter ([LetteredText]): "letters:<text>". */
    fun letters(text: LetteredText) = "letters:" + text.name.lowercase()

    /** The feature of how alike the values of a facet the sites share are: "facet:<facet>". */
    fun facet(family: String) = "facet:$family"

    /** The feature of whether both have the layer: "<layer>?". */
    fun has(feature: String) = "$feature?"

    /**
     * The feature of the two sites a pair is of, whichever is the first: "sites:<site>|<site>", in their order — a site
     * and itself, or two.
     */
    fun sites(site: String, other: String) = SITES + listOf(site, other).sorted().joinToString(SITES_APART)

    /** The features every pair of works may have, before those of its facets and its sites. */
    val HEAD: List<String> =
        listOf(
            TITLE,
            TITLE_WITHIN,
            TITLE_HOLDING,
            DESCRIPTION,
            has(DESCRIPTION),
            SIZE,
            has(SIZE),
            SAME_AUTHOR,
            AUTHORS,
            has(AUTHORS),
            AUTHORS_WITHIN,
            AUTHORS_HOLDING,
            TITLE_VECTOR,
            has(TITLE_VECTOR),
            PARTLY_SAME_AUTHOR,
        ) + LetteredText.entries.flatMap { listOf(letters(it), has(letters(it))) } + listOf(MANNER, has(MANNER))

    /** The layout of the features of the pairs of the [layers]: of every facet and every two sites any of them has. */
    fun layoutOf(layers: Collection<PairLayers>): WorkLayout =
        WorkLayout(
            layers.flatMapTo(HashSet()) { it.facets.keys }.sorted(),
            layers.mapTo(HashSet()) { sites(it.site, it.otherSite) }.sorted(),
        )
}

/**
 * THE LAYOUT OF THE FEATURES OF PAIRS OF WORKS of the facets [families] and of the two sites [sitePairs] ([WorkPairs]):
 * a pair's layers made its features ([features]) — a facet or two sites not of it left out.
 */
class WorkLayout(families: List<String>, sitePairs: List<String>) {
    val layout =
        PairLayout(
            WorkPairs.HEAD +
                families.flatMap { listOf(WorkPairs.facet(it), WorkPairs.has(WorkPairs.facet(it))) } +
                sitePairs
        )

    private val familyAt = families.withIndex().associate { it.value to WorkPairs.HEAD.size + 2 * it.index }
    private val sitesAt =
        sitePairs.withIndex().associate { it.value to WorkPairs.HEAD.size + 2 * families.size + it.index }

    /** The features of the pair of the [layers]. */
    fun features(layers: PairLayers): PairFeatures {
        val v = FloatArray(layout.size)
        fun put(name: String, x: Float) {
            v[layout.places.getValue(name)] = x
        }
        fun layer(name: String, x: Float?) {
            if (x == null) return
            put(name, x)
            put(WorkPairs.has(name), 1f)
        }
        put(WorkPairs.TITLE, layers.title)
        put(WorkPairs.TITLE_WITHIN, layers.titleWithin)
        put(WorkPairs.TITLE_HOLDING, layers.titleHolding)
        layer(WorkPairs.DESCRIPTION, layers.description)
        layer(WorkPairs.SIZE, layers.size)
        if (layers.sameAuthor) put(WorkPairs.SAME_AUTHOR, 1f)
        if (layers.partlySameAuthor) put(WorkPairs.PARTLY_SAME_AUTHOR, 1f)
        layers.authors?.let {
            layer(WorkPairs.AUTHORS, it.alike)
            put(WorkPairs.AUTHORS_WITHIN, it.within)
            put(WorkPairs.AUTHORS_HOLDING, it.holding)
        }
        layer(WorkPairs.TITLE_VECTOR, layers.titleVector)
        layers.letters.forEach { (text, x) -> layer(WorkPairs.letters(text), x) }
        layer(WorkPairs.MANNER, layers.manner)
        layers.facets.forEach { (family, x) ->
            familyAt[family]?.let {
                v[it] = x
                v[it + 1] = 1f
            }
        }
        sitesAt[WorkPairs.sites(layers.site, layers.otherSite)]?.let { v[it] = 1f }
        return PairFeatures(v, alike(layers))
    }

    /** How alike the two are as a whole: the mean of the layers both have, the facets' mean one of them. */
    private fun alike(layers: PairLayers): Double =
        listOfNotNull(
                layers.title,
                layers.authors?.alike,
                layers.description,
                layers.size,
                layers.facets.values.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
            )
            .map { it.toDouble() }
            .average()
}
