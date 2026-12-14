package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.tag.WholeLinks
import io.github.vlsergey.recommend4me.vector.Vectors

/**
 * THE BASIS OF A FACET'S MODEL: the fingerprint of everything it learns from, of every work's ([WorkBases.prints]) and
 * of the facet's whole ([of]). A model fitted on another basis is fitted again.
 */
internal object FacetBasis {
    /**
     * The fingerprint of the whole facet of every work, of what its [works] printed of them. The values chosen from
     * ([values]) and their groups ([grouped]) are part of what is learnt: a universe added or removed, a sex learnt of
     * a character, fits again. And the names the values go by ([hintNames]): an alias added to the dictionary is a new
     * text to learn from. [hierarchy]: every link of the tags under others of the facet — a tag put under another is
     * learnt again. [cast]: how the site's line of characters and pairings was read
     * ([TaskCast.signature][io.github.vlsergey.recommend4me.cast.TaskCast.signature]), null of a facet that reads none.
     */
    fun of(
        works: WorksPrint,
        values: List<String>,
        grouped: List<ValueGrouping>,
        hintNames: Map<String, List<String>>,
        hierarchy: WholeLinks?,
        cast: String?,
    ): Long =
        Vectors.keyOf(
            works.works().toString() +
                "\u0002" +
                values.joinToString("\u0001") +
                "\u0002" +
                grouped.joinToString("\u0001") { g ->
                    g.name + "=" + g.of.joinToString(",") { groups -> groups.joinToString("+") { g.groups[it] } }
                } +
                "\u0002" +
                Vectors.keyOf(
                    hintNames.entries
                        .sortedBy { it.key }
                        .joinToString("\u0001") { (v, names) -> v + "=" + names.joinToString("|") }
                ) +
                "\u0002" +
                (hierarchy?.signature() ?: "") +
                "\u0002" +
                works.others() +
                // Only of a facet that reads the line: the bases of the others stay as they were
                (cast?.let { "\u0002cast=$it" } ?: "")
        )
}

/**
 * THE FINGERPRINTS OF EVERY WORK OF A PASS OVER A FACET ([FacetBasis.of]), given a portion after another in the order
 * of the works' ids ([add]) and never held: every work's own ([WorkBases.prints]) with the facet's own values as the
 * site and the user give them, and its other facets' values so — one of them changed is learnt from again. NOT WHAT THE
 * MODEL GAVE of the other facets: each refit of one changes what the next reads, the circle never settles, and every
 * start would fit every facet again for nothing new. The values the facet learns from besides the site's (the examples,
 * the drafts) are of the facet itself, left out of the others: they are the site's and the user's alone. The same
 * whatever the portions: the works one after another as if read at once.
 */
internal class WorksPrint(private val facet: String) {
    private val works = Vectors.keyHash()
    private val others = Vectors.keyHash()
    private var first = true

    /** The works of a portion [read], in its order. */
    fun add(read: WorksRead) {
        val ids = read.ids
        val bases = read.bases
        val prints = bases.prints
        val facets = bases.facets
        ids.indices.forEach { i ->
            if (!first) {
                works.update(SEPARATOR)
                others.update(SEPARATOR)
            }
            first = false
            val own = facets[i].firstOrNull { it.first == facet }?.second.orEmpty()
            works.update("${ids[i]}:${prints[i]}:$own".toByteArray())
            others.update(
                (ids[i].toString() + ":" + facets[i].filter { it.first != facet }.joinToString(";") { it.second })
                    .toByteArray()
            )
        }
    }

    /** The print of every work's own fingerprint: asked once, at the end of the walk. */
    fun works(): Long = Vectors.keyOf(works)

    /** The print of every work's other facets: asked once, at the end of the walk. */
    fun others(): Long = Vectors.keyOf(others)

    private companion object {
        /** Between two works. */
        private val SEPARATOR = ",".toByteArray()
    }
}
