package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.matrix.Blas
import io.github.vlsergey.recommend4me.matrix.Floats

/** A window of a part of a work's text, as the encoder cut it: by its number among the part's, and its vector. */
internal class Passage(val partId: String, val number: Int, val vector: FloatArray)

/**
 * OF EVERY TAG ITS [TOP] WINDOWS OF A WORK CLOSEST TO IT, by its closest name: every name of every tag held against a
 * block of windows at a time — a product of the two matrices. What the pieces of the tags' names are then read against
 * ([ClosestSpans]), those windows read by their pieces: a window is a few hundred pieces squeezed into one vector, the
 * place of a name in it is the pieces'.
 */
internal class ClosestPassages
private constructor(
    /** The tags' ids, in the order of their names' [vectors]. */
    private val tagIds: LongArray,
    /** Every tag's names' vectors, a list a tag. */
    vectors: Collection<List<FloatArray>>,
    /** The length of a vector. */
    private val dim: Int,
) {
    /** Of every tag the closenesses of its closest passages, the closest first; -∞ where there is none. */
    val best = Array(tagIds.size) { DoubleArray(TOP) { Double.NEGATIVE_INFINITY } }

    /** Of every tag the indices of its closest passages, in the order of [best]; -1 where there is none. */
    val at = Array(tagIds.size) { IntArray(TOP) { -1 } }

    /** The tag of every name, a row of [names] each. */
    private val owners: IntArray = vectors.withIndex().flatMap { (t, names) -> List(names.size) { t } }.toIntArray()

    /** Every name of every tag a row of [dim]. */
    private val names = Floats(owners.size * dim)

    /** Of the tags their closeness to the passage held: by its closest name. */
    private val ofTag = DoubleArray(tagIds.size)

    init {
        var row = 0
        vectors.forEach { list ->
            list.forEach { v ->
                for (q in 0 until dim) names[row * dim + q] = v[q]
                row++
            }
        }
    }

    /** The [passages] held against every name, a block of them at a time. */
    private fun hold(passages: List<Passage>) {
        val block = minOf(passages.size, BLOCK)
        val p = Floats(block * dim)
        val s = Floats(block * owners.size)
        for (from in passages.indices step block) {
            val rows = minOf(block, passages.size - from)
            for (k in 0 until rows) {
                val v = passages[from + k].vector
                for (q in 0 until dim) p[k * dim + q] = v[q]
            }
            Blas.gemm(false, true, rows, owners.size, dim, p, 0, dim, names, 0, dim, s, 0, owners.size)
            for (k in 0 until rows) offer(from + k, s, k * owners.size)
        }
    }

    /**
     * The passage [index] offered to every tag by its closest name — its closenesses to the names in [s] from [offset]
     * on: kept among a tag's closest when it is one.
     */
    private fun offer(index: Int, s: Floats, offset: Int) {
        ofTag.fill(Double.NEGATIVE_INFINITY)
        for (n in owners.indices) {
            val t = owners[n]
            val c = s[offset + n].toDouble()
            if (c > ofTag[t]) ofTag[t] = c
        }
        for (t in tagIds.indices) {
            val c = ofTag[t]
            if (c > best[t][TOP - 1]) keep(t, c, index)
        }
    }

    /** The passage [index] of the closeness [c] put among the closest of the tag [t], in order; the last one out. */
    private fun keep(t: Int, c: Double, index: Int) {
        var place = TOP - 1
        while (place > 0 && best[t][place - 1] < c) {
            best[t][place] = best[t][place - 1]
            at[t][place] = at[t][place - 1]
            place--
        }
        best[t][place] = c
        at[t][place] = index
    }

    companion object {
        /** The passages a tag's closeness is the mean of. */
        const val TOP = 3

        /** Passages held against the tags at once: memory, not meaning. */
        private const val BLOCK = 256

        /**
         * Of every tag of [tagIds] — its names' [vectors] in the same order — its closest of the [passages] (not
         * empty).
         */
        fun of(passages: List<Passage>, tagIds: LongArray, vectors: Collection<List<FloatArray>>): ClosestPassages =
            ClosestPassages(tagIds, vectors, passages.first().vector.size).also { it.hold(passages) }
    }
}
