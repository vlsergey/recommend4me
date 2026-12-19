package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.CudaEvents
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.OnCard

/**
 * A STEP OF EVERY MODEL OF AN ENSEMBLE ON THE CARD ([Ensemble] with its items' features and its pairs there): the loss
 * and the gradient of every slot, every number of it there — the items' features' products ([ItemProducts]), the
 * values' and the names' ([PairsOnCard]), the pairs and the names, the penalty — of the point in the slots ([slots]),
 * the gradient left there. The timestamps are recorded on the stream and read once the losses have returned.
 */
@OnCard
internal class EnsembleOnCard(
    private val r: Int,
    private val products: ItemProducts,
    private val onCard: ProductsOnCard,
    private val pairs: PairsOnCard,
    /** The model each slot holds, the held-out fold, the training's weight and the penalties of every model. */
    private val slotModel: IntArray,
    private val heldOut: IntArray,
    private val totals: FloatArray,
    private val penalties: Penalties,
    private val timing: FitTiming,
    /**
     * Whether the weights of the items' features and their slopes are kept here for the whole descent
     * ([WeightsOnCard]): the products read and write them here, and no step sends them or takes them back. The other
     * four pieces of a point go on as they were — thousands of numbers, sent at a step.
     */
    private val weightsKept: Boolean,
) : AutoCloseable {
    private val clock = lazy { CudaEvents(onCard.cublas, STEP_MARKS) }
    private val events by clock

    /** The point and the gradient of every slot on the card: where the search keeps them too ([SearchOnCard]). */
    val slots = pairs.slots(onCard.aT, onCard.gA)

    /**
     * The loss of the first [k] slots into [losses], of their points in the main memory ([points], every slot's,
     * [Ensemble]'s — A sent by the items' features' product), every number of the step on the card, the gradients taken
     * back into [grads] and the slopes of A into [gA].
     */
    fun step(
        k: Int,
        losses: FloatArray,
        points: Array<Pieces>,
        grads: Array<Pieces>,
        gA: Floats,
        pointThere: Boolean,
    ) {
        if (!pointThere) slots.send(k, points)
        val kr = k * r
        val coordinates = events.mark()
        products.coordinates(kr, keep = true, pointThere = pointThere || weightsKept)
        val names = events.mark()
        pairs.coordinates(k, onCard.aT)
        val evaluation = events.mark()
        pairs.evaluate(k, slotModel, heldOut, totals, onCard.uT, onCard.duT)
        val gradients = events.mark()
        products.gradient(kr, duOnCard = true, bringBack = false)
        pairs.gradient(k, onCard.gA)
        val penalty = events.mark()
        pairs.finish(k, slotModel, penalties, slots, losses) { events.mark() }
        val elapsed = events.intervals()
        timing.features += elapsed[coordinates] + elapsed[gradients]
        timing.rest += elapsed[names] + elapsed[penalty]
        timing.pairs += elapsed[evaluation]
        // Left here when the search reads the gradient here ([pointThere]), the slopes of the weights when the
        // descent keeps them here ([weightsKept]): nothing of it crosses the bus
        if (!pointThere) {
            slots.bring(k, grads)
            if (!weightsKept) onCard.gA.download(gA, 0, 0, k * slots.sizes[0])
        }
    }

    /**
     * The held-out loss of the models in the first [k] slots, of their points in the main memory ([points], every
     * slot's, A there too), into [into], and of the values [unseenOf] a model's fold — no item outside it has them —
     * into [unseen] besides, as [Bilinear.heldOutLoss] makes it: the items' and the values' coordinates made of them
     * here, then every pair of the items of each fold at once ([PairsOnCard.heldOut]), where the processor went through
     * them one by one — of the tags of 75 707 works and 9871 values, a minute and more on one thread.
     */
    fun heldOut(
        m: Int,
        k: Int,
        points: Array<Pieces>,
        into: List<Bilinear.Held>,
        unseen: List<Bilinear.Held>,
        unseenOf: (Int) -> BooleanArray,
        pointThere: Boolean,
    ) {
        val marks = IntArray(k * m)
        for (slot in 0 until k) {
            val of = unseenOf(heldOut[slotModel[slot]])
            for (v in 0 until m) if (of[v]) marks[slot * m + v] = 1
        }
        if (!pointThere) slots.send(k, points)
        products.coordinates(k * r, keep = true, pointThere = pointThere || weightsKept)
        pairs.coordinates(k, onCard.aT)
        val sums = pairs.heldOut(k, slotModel, heldOut, marks, onCard.uT)
        for (slot in 0 until k) {
            val at = slot * PairsOnCard.HELD_SUMS
            into[slotModel[slot]].addAt(sums, at)
            unseen[slotModel[slot]].addAt(sums, at + PairsOnCard.HELD_SUMS / 2)
        }
    }

    override fun close() {
        if (clock.isInitialized()) events.close()
    }

    private companion object {
        const val STEP_MARKS = 6
    }

    /** The sums of a slot's held-out pairs, four of [sums] from [at]: Σ w, Σ w l, Σ w l², Σ w². */
    private fun Bilinear.Held.addAt(sums: DoubleArray, at: Int) {
        var q = at
        addSums(sums[q++], sums[q++], sums[q++], sums[q])
    }
}
