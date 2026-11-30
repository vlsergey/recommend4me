package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.ByteMatrix
import io.github.vlsergey.recommend4me.matrix.SparseRows
import java.util.stream.IntStream
import kotlin.math.sqrt

/**
 * THE LETTERS OF A TITLE OR OF THE NAMES OF THE AUTHORS AS THE SEARCH OF DUPLICATES COMPARES THEM (user, 2026-11-18:
 * the titles and the authors compared as strings, not as vectors of meaning — approximately and fast): the string
 * normalized ([normalized]), then the counts of its trigrams, each in one of [WIDTH] buckets by its hash ([rows]) — the
 * cosine of two such rows how alike the two strings are letter by letter, the product over the lengths how much of
 * either the other has ([io.github.vlsergey.recommend4me.duplicate.Lexical]).
 */
internal object Letters {
    /** The buckets of the trigrams: a row of a work, of every title and every name of authors. */
    const val WIDTH = 512

    /** The bits of a bucket's number: [WIDTH] is two to their power. */
    private const val BITS = 9

    /** Fibonacci's multiplier: the hash of a trigram spread over the bits before the highest taken. */
    private const val SPREAD = -1640531535

    private const val PRIME = 31

    /** The letters of a trigram. */
    private const val TRIGRAM = 3

    /**
     * The [text] as it is compared: lower case, every run of what is no letter nor digit one space, trimmed (user,
     * 2026-11-18).
     */
    fun normalized(text: String): String {
        val out = StringBuilder(text.length)
        var space = false
        text.lowercase().forEach { c ->
            if (c.isLetterOrDigit()) {
                if (space && out.isNotEmpty()) out.append(' ')
                space = false
                out.append(c)
            } else space = true
        }
        return out.toString()
    }

    /**
     * Of every string of [texts] — none of one of none —, its trigrams' counts as a unit row, in half precision, only
     * those not nought kept (a short text's twenty of [WIDTH], owner, 2026-11-20: the search ran out of memory), and
     * the counts' length (nought of a string of no trigram): a row a string, side by side on every core.
     */
    fun rows(texts: List<String?>): Pair<SparseRows, FloatArray> {
        val lengths = FloatArray(texts.size)
        val rows =
            SparseRows.filled(texts.size, WIDTH) { i, into ->
                counted(texts[i], into)?.let { lengths[i] = it } != null
            }
        return rows to lengths
    }

    /**
     * The same of long texts — a description, of hundreds of trigrams —, every row whole, a byte a number with a scale
     * a row ([ByteMatrix]): kept so from here to the card's kernels (2026-11-23: of halves, 1 KB a work, read of every
     * pair the graph compares; a byte moves the cosine of two by a few thousandths).
     */
    fun wholeRows(texts: List<String?>): Pair<ByteMatrix, FloatArray> {
        val rows = ByteMatrix(texts.size, WIDTH)
        val lengths = FloatArray(texts.size)
        val buffer = ThreadLocal.withInitial { FloatArray(WIDTH) }
        IntStream.range(0, texts.size).parallel().forEach { i ->
            val into = buffer.get()
            counted(texts[i], into)?.let { length ->
                lengths[i] = length
                rows.put(i, into)
                into.fill(0f)
            }
        }
        return rows to lengths
    }

    /** The trigrams of [text], those of its row not nought ([Trigrams]); none of a string of none. */
    fun trigrams(text: String?): Trigrams? {
        val into = FloatArray(WIDTH)
        val length = counted(text, into) ?: return null
        val at = into.indices.filter { into[it] != 0f }.toIntArray()
        return Trigrams(at, FloatArray(at.size) { into[at[it]] }, length)
    }

    /**
     * The counts of the trigrams of [text] as a unit row, written into [into] — nought before —, and their length; none
     * of a string of none, [into] left as it was.
     */
    private fun counted(text: String?, into: FloatArray): Float? {
        val normal = text?.let(::normalized)?.takeIf { it.isNotEmpty() } ?: return null
        // Padded by a space either side: a word's first and last letters a trigram of their own
        val last = normal.length + 1
        fun at(k: Int) = if (k == 0 || k == last) ' ' else normal[k - 1]
        for (k in 0..last + 1 - TRIGRAM) {
            val hash = (at(k).code * PRIME + at(k + 1).code) * PRIME + at(k + 2).code
            into[(hash * SPREAD) ushr (Int.SIZE_BITS - BITS)]++
        }
        var sum = 0.0
        for (c in into) sum += c.toDouble() * c
        val length = sqrt(sum).toFloat()
        for (q in into.indices) into[q] /= length
        return length
    }
}

/**
 * A string's trigrams as [Letters] counts them, of one string alone: the buckets not nought, ascending ([at]), their
 * values of the unit row, and the counts' [length] — two strings compared letter by letter ([lexical]) with no row of
 * [Letters.WIDTH] made of a pair.
 */
internal class Trigrams(private val at: IntArray, private val values: FloatArray, private val length: Float) {
    /** How alike this string and the [other] are letter by letter. */
    fun lexical(other: Trigrams): Lexical {
        var cosine = 0f
        var i = 0
        var j = 0
        while (i < at.size && j < other.at.size) {
            when {
                at[i] < other.at[j] -> i++
                at[i] > other.at[j] -> j++
                else -> cosine += values[i++] * other.values[j++]
            }
        }
        return Lexical.of(cosine, length, other.length)
    }
}
