package io.github.vlsergey.recommend4me.setvector

/**
 * A set of vectors of any size — a work's screenshots, its reviews — as one vector of fixed length, without averaging
 * away the single unusual one: a sliced-Wasserstein embedding (Naderializadeh et al., "Pooling by Sliced-Wasserstein
 * Embedding", NeurIPS 2021). The set is a sample of a distribution; it is projected on a few directions, and along each
 * the quantiles of the projections are taken — the 5th percentile, the quartiles, the 95th. A few pictures or lines
 * unlike the rest move an outer quantile of some direction instead of a hundredth of a mean; one vector and thirty give
 * the same length.
 *
 * THE DIRECTIONS ARE NOT LEARNT FROM THE RATINGS, of which there are a hundred and fifty, but from the whole catalogue:
 * they are its principal components (of a sample of all instances, a constant of the type: [SetDirections]), and a
 * projection is counted in standard deviations of the catalogue along it. The ranking line then weighs the quantiles
 * like any other feature.
 */
class SetEmbedding(
    private val center: FloatArray,
    private val directions: List<FloatArray>,
    private val scales: FloatArray,
) {

    val dim: Int
        get() = directions.size * QUANTILES.size

    /** The embedding of the set; null for an empty one. */
    fun of(instances: List<FloatArray>): FloatArray? = quantiles(project(instances), null)

    /** The projections of every instance on every direction, in standard deviations: [direction][instance]. */
    fun project(instances: List<FloatArray>): Array<DoubleArray> =
        Array(directions.size) { s ->
            val direction = directions[s]
            DoubleArray(instances.size) { i ->
                val v = instances[i]
                var p = 0.0
                for (k in v.indices) p += (v[k] - center[k]) * direction[k]
                p / scales[s]
            }
        }

    /**
     * The embedding of the instances whose [keep] is true (all when null) from their [projections] — so a set without
     * one of its members costs sorting, not projecting again.
     */
    fun quantiles(projections: Array<DoubleArray>, keep: BooleanArray?): FloatArray? {
        val n = keep?.count { it } ?: projections.firstOrNull()?.size ?: 0
        if (n == 0) return null
        val out = FloatArray(dim)
        val sorted = DoubleArray(n)
        projections.forEachIndexed { s, all ->
            var j = 0
            for (i in all.indices) if (keep == null || keep[i]) sorted[j++] = all[i]
            sorted.sort()
            QUANTILES.forEachIndexed { q, level ->
                val at = level * (n - 1)
                val lo = at.toInt()
                val hi = minOf(lo + 1, n - 1)
                out[s * QUANTILES.size + q] = (sorted[lo] + (at - lo) * (sorted[hi] - sorted[lo])).toFloat()
            }
        }
        return out
    }

    companion object {
        /**
         * Not the lowest and the highest: they run further out the bigger the set — of five thousand phrases of reviews
         * than of fifty — and would tell how many reviews a work has. The 5th and the 95th percentiles stay where they
         * are as the set grows.
         */
        @JvmField val QUANTILES = doubleArrayOf(0.05, 0.25, 0.5, 0.75, 0.95)
    }
}
