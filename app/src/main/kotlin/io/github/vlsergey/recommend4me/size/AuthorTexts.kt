package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.TextCounts
import io.github.vlsergey.recommend4me.work.WorkClusters

/** A site item as the texts of its authors are summed of it: its key, what its own text is made of, its authors. */
internal class AuthoredText(val key: ItemKey, val text: TextCounts?, val authors: LongArray)

/**
 * WHAT THE OTHER TEXTS OF A WORK'S AUTHORS ARE MADE OF, as the model of the words to a character learns of them
 * ([WordsPerChar.TEXT_FEATURES]): of every normalized author the counts of the texts of their works summed — of a work
 * of several items the text of the item of the most words, once — of the items the reading read; of a work, its
 * authors' less its own work's text, of every author of it the work's text was summed of. Summed of the same counts it
 * takes away (2026-12-02: the counts kept on an author, summed of the works' tops, less an item's own of the index,
 * left of an author of one work the difference of two texts — of 44 % of the authors the kept sum was not the items' —,
 * and the feature told nothing).
 */
internal class AuthorTexts
private constructor(
    private val clusters: WorkClusters,
    private val sums: Map<Long, TextCounts>,
    /** Of every work of several items, the item its text was summed of: its text and its authors. */
    private val chosen: Map<ItemKey, AuthoredText>,
) {
    /** Of the [item], what the texts of its authors but its work's are made of ([WordsPerChar.featuresOf]); none. */
    fun of(item: AuthoredText): DoubleArray? {
        if (item.authors.isEmpty()) return null
        val work = if (clusters.linked(item.key)) chosen[workOf(clusters, item.key)] else item
        var sum = TextCounts.NONE
        item.authors.forEach { a ->
            sums[a]?.let { sum = sum.plus(it) }
            // Its work's text taken away of an author it was summed of
            if (work?.text != null && a in work.authors) sum = sum.plus(work.text, -1)
        }
        return WordsPerChar.featuresOf(sum)
    }

    companion object {
        /** The texts of the authors of every one of the [items], of the works the [clusters] make of them. */
        fun of(items: Sequence<AuthoredText>, clusters: WorkClusters): AuthorTexts {
            val sums = HashMap<Long, TextCounts>()
            val chosen = HashMap<ItemKey, AuthoredText>()
            fun add(item: AuthoredText) =
                item.authors.forEach { a -> sums[a] = (sums[a] ?: TextCounts.NONE).plus(item.text!!) }
            items
                .filter { it.text != null && it.authors.isNotEmpty() }
                .forEach { item ->
                    if (!clusters.linked(item.key)) add(item)
                    else
                        chosen.merge(workOf(clusters, item.key), item) { a, b ->
                            if (b.text!!.words > a.text!!.words) b else a
                        }
                }
            chosen.values.forEach(::add)
            return AuthorTexts(clusters, sums, chosen)
        }

        /** The work of several items the [key] is of, by the first of its items' keys. */
        private fun workOf(clusters: WorkClusters, key: ItemKey): ItemKey =
            clusters.members(key).minBy { it.toString() }
    }
}
