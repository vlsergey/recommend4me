package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.OnCard

/**
 * THE POINT AND THE GRADIENT OF EVERY SLOT OF AN ENSEMBLE ON THE CARD, where the products read and write them: five
 * pieces of each — the weights A, B, E, the biases, the pair's own weights — [sizes] numbers of each piece a slot, the
 * slots one after another ([point], [gradient]). A model's numbers are the pieces' one after another
 * ([TransposedLayout]): [size] of them.
 */
@OnCard
internal class SlotsOnCard(
    val point: List<Cublas.DeviceFloats>,
    val gradient: List<Cublas.DeviceFloats>,
    val sizes: IntArray,
) {
    init {
        require(point.size == PIECES && gradient.size == PIECES && sizes.size == PIECES) { "not five pieces" }
    }

    /** A model's numbers. */
    val size: Int = sizes.sum()

    /**
     * The pieces of the first [k] slots of the point but A — which the items' features' product sends
     * ([ItemProducts.coordinates]) — sent from the main memory's [points] (each slot's, [Ensemble]'s).
     */
    fun send(k: Int, points: Array<Pieces>) =
        moved(k, points) { device, at, host, hostAt, n -> device.upload(host, hostAt, at, n) }

    /** The pieces of the first [k] slots of the gradient but A — taken back by its own — taken into [grads]. */
    fun bring(k: Int, grads: Array<Pieces>) =
        moved(k, grads, gradient = true) { device, at, host, hostAt, n -> device.download(host, hostAt, at, n) }

    /**
     * Every piece of the point of the [slot], A among them, taken into [into]: what the search on the card leaves there
     * ([SearchOnCard]), where the fitting reads the minimum.
     */
    fun bringPoint(slot: Int, into: Pieces) {
        for (q in 0 until PIECES) {
            point[q].download(into.floats[q], into.at[q], slot.toLong() * sizes[q], sizes[q])
        }
    }

    private inline fun moved(
        k: Int,
        pieces: Array<Pieces>,
        gradient: Boolean = false,
        move: (Cublas.DeviceFloats, Long, Floats, Int, Int) -> Unit,
    ) {
        val on = if (gradient) this.gradient else point
        // EnsemblePoint lays out every model of each piece contiguously, in slot order.
        if (k == 0) return
        val first = pieces.first()
        for (q in 1 until PIECES) {
            check(
                (0 until k).all { slot ->
                    pieces[slot].floats[q] === first.floats[q] && pieces[slot].at[q] == first.at[q] + sizes[q] * slot
                }
            )
            move(on[q], 0L, first.floats[q], first.at[q], k * sizes[q])
        }
    }

    companion object {
        /** A, B, E, the biases, the pair's own weights. */
        const val PIECES = 5
    }
}
