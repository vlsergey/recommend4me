package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.matrix.Blas
import io.github.vlsergey.recommend4me.matrix.Floats

/**
 * A passage of a work's text — a window of a part, as the encoder cut it — by its number among the part's, its vector,
 * and the hash of its text where it is to be told apart from one answered on (null where none of its part is).
 */
internal class Passage(val partId: String, val number: Int, val vector: FloatArray, val hash: String?)

/**
 * OF EVERY TAG ITS [TOP] PASSAGES OF A WORK CLOSEST TO IT, by its closest name, a passage answered on for the tag left
 * out: every name of every tag held against a block of passages at a time — a product of the two matrices.
 */
internal class ClosestPassages
private constructor(
    /** The tags' ids, in the order of their names' [vectors]. */
    private val tagIds: LongArray,
    /** Every tag's names' vectors, a list a tag. */
    vectors: Collection<List<FloatArray>>,
    /** The length of a vector. */
    private val dim: Int,
    /** The passages answered on for a tag, by the hash of their text: tag to hash. */
    private val answered: Set<Pair<Long, String>>,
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
            for (k in 0 until rows) offer(passages[from + k].hash, from + k, s, k * owners.size)
        }
    }

    /**
     * The passage [index] (its text's [hash], where it is told) offered to every tag by its closest name — its
     * closenesses to the names in [s] from [offset] on: kept among a tag's closest when it is one, and not answered on
     * for the tag.
     */
    private fun offer(hash: String?, index: Int, s: Floats, offset: Int) {
        ofTag.fill(Double.NEGATIVE_INFINITY)
        for (n in owners.indices) {
            val t = owners[n]
            val c = s[offset + n].toDouble()
            if (c > ofTag[t]) ofTag[t] = c
        }
        for (t in tagIds.indices) {
            val c = ofTag[t]
            if (c > best[t][TOP - 1] && (hash == null || (tagIds[t] to hash) !in answered)) keep(t, c, index)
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
         * empty), a passage [answered] on for it left out.
         */
        fun of(
            passages: List<Passage>,
            tagIds: LongArray,
            vectors: Collection<List<FloatArray>>,
            answered: Set<Pair<Long, String>>,
        ): ClosestPassages =
            ClosestPassages(tagIds, vectors, passages.first().vector.size, answered).also { it.hold(passages) }
    }
}
