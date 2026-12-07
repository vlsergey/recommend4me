package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.ItemTops
import io.github.vlsergey.recommend4me.manner.LanguageSnapshot
import io.github.vlsergey.recommend4me.manner.TypeManners
import io.github.vlsergey.recommend4me.matrix.ByteMatrix
import io.github.vlsergey.recommend4me.matrix.Rows
import kotlin.math.sqrt

/**
 * HOW A SITE'S WORKS ARE WRITTEN, AS THE SEARCH OF DUPLICATES COMPARES THEM (owner, 2026-12-07: "add the feature, the
 * shifts from the language, 100 words"): of every work of the search, the shifts of the shares of the first
 * [TypeManners.WORDS] words of its language's top in its own top from their shares in the language
 * ([io.github.vlsergey.recommend4me.manner.LanguageShifts]) — of the site's item's own top, not of the normalized
 * work's: two versions of one work on two sites are two texts —, a unit row a byte a number ([rows]), and the number of
 * the language ([languages]: [LanguageSnapshot.number], nought of a work of no top, of a language of no top, or of no
 * word of it). The language the item's top was made of, else the one it shares the most of its words with.
 */
internal class MannersCompared(val rows: Rows, val languages: IntArray)

/**
 * The manners of the works of a type as the search reads them ([MannersCompared]): of the sites' items' [tops], by the
 * [snapshot]'s tops of the languages — the shifts from every language's made once.
 */
internal class MannersOfType(private val tops: ItemTops, private val snapshot: LanguageSnapshot) {
    private val shiftsOf = snapshot.everyShifts(TypeManners.WORDS)

    /**
     * Of the works [ids] of the [source], ascending, their manners: their tops read by their keys a portion at a time,
     * the shifts of each portion worked out side by side.
     */
    fun of(source: String, ids: List<Long>): MannersCompared {
        val at = HashMap<Long, Int>(ids.size * 2).also { m -> ids.forEachIndexed { i, id -> m[id] = i } }
        val rows = ByteMatrix(ids.size, TypeManners.WORDS)
        val languages = IntArray(ids.size)
        tops.forEachOf(ids.map { ItemKey(source, it) }) { portion ->
            portion.entries.parallelStream().forEach { (item, kept) ->
                val i = at.getValue(item.id)
                val language = kept.made.language ?: snapshot.likeliest(kept.top) ?: return@forEach
                val shifts = shiftsOf[language]?.of(kept.top) ?: return@forEach
                val length = sqrt(shifts.sumOf { it.toDouble() * it })
                if (length == 0.0) return@forEach
                for (k in shifts.indices) shifts[k] = (shifts[k] / length).toFloat()
                // Every work its own row: the rows of a matrix put side by side, each by one thread
                rows.put(i, shifts)
                languages[i] = snapshot.number(language)
            }
        }
        return MannersCompared(rows, languages)
    }
}
