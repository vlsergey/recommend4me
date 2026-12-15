package io.github.vlsergey.recommend4me.fulltext

import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import jdk.incubator.vector.FloatVector
import jdk.incubator.vector.VectorOperators
import kotlin.math.sqrt

/**
 * The centre of one kind of a site's full-text vectors — of its chapters' windows, or of one of its texts searched by
 * meaning — by the encoder of the windows ([FullTextCentres]): its [key], kept with every text whose full-text vectors
 * it made, the [centre] itself — none of a site whose centres were never computed, its vectors turned as they are — and
 * the root of the mean square of the vectors' distance from it ([spread]), what a window's score by its bits is scaled
 * by to be held against the windows of another centre.
 */
class FullTextCentre(val key: String, val centre: FloatArray?, val spread: Float) {
    /**
     * The vector [v] less the centre, turned by the rotation of its size ([FullTextRotation]): every row's product by
     * the lanes of the processor's vectors, summed in another order than one by one — the last digits alone moved (a
     * tenth of the time a chapter took, done number after number, 2026-11-26).
     */
    fun turned(v: FloatArray): FloatArray {
        val less = centre?.let { c -> FloatArray(v.size) { v[it] - c[it] } } ?: v
        val rotation = FullTextRotation.of(v.size)
        val bound = LANES.loopBound(less.size)
        return FloatArray(rotation.size) { k ->
            val row = rotation[k]
            var sums = FloatVector.zero(LANES)
            var i = 0
            while (i < bound) {
                sums = FloatVector.fromArray(LANES, row, i).fma(FloatVector.fromArray(LANES, less, i), sums)
                i += LANES.length()
            }
            var s = sums.reduceLanes(VectorOperators.ADD)
            while (i < less.size) {
                s += row[i] * less[i]
                i++
            }
            s
        }
    }

    /** The product of the centre and the vector [q]: what a line's closeness to every window of it begins with. */
    fun dot(q: FloatArray): Float = centre?.let { c -> q.indices.fold(0f) { s, i -> s + c[i] * q[i] } } ?: 0f

    companion object {
        /** The lanes of the processor's vectors of numbers. */
        private val LANES = FloatVector.SPECIES_PREFERRED

        /** The key of no centre: the vectors turned as they are. */
        const val NONE = "none"

        /** The centre of a kind of vectors never computed: none, the vectors of unit length spread around nought. */
        val none = FullTextCentre(NONE, null, 1f)
    }
}

/**
 * THE ROTATION THE FULL-TEXT VECTORS ARE TURNED BY before their bits are taken, as RaBitQ turns them: of every size of
 * vectors one, a random orthogonal matrix drawn of the same seed every time — the rows of numbers of a normal law made
 * orthonormal one after another (Gram-Schmidt) —, so a vector turned on any machine on any day is turned alike, and
 * nothing of it is kept. Made once a size as the application first turns a vector of it, and held: no copy of what a
 * database keeps, a constant made of the [SEED].
 */
object FullTextRotation {
    private val made = ConcurrentHashMap<Int, Array<FloatArray>>()

    /** The rotation of vectors of [d] numbers. */
    fun of(d: Int): Array<FloatArray> = made.computeIfAbsent(d) { rotation(it, Random(SEED)) }

    private fun rotation(d: Int, draw: Random): Array<FloatArray> {
        val rows = ArrayList<DoubleArray>()
        repeat(d) {
            val v = DoubleArray(d) { draw.nextGaussian() }
            rows.forEach { r ->
                val p = (0 until d).sumOf { v[it] * r[it] }
                for (i in 0 until d) v[i] -= p * r[i]
            }
            val n = sqrt(v.sumOf { it * it })
            rows += DoubleArray(d) { v[it] / n }
        }
        return Array(d) { k -> FloatArray(d) { rows[k][it].toFloat() } }
    }

    /** The seed every rotation is drawn of. */
    private const val SEED = 20_261_216L
}
