package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.CardMemory
import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.matrix.NoCardRoom
import io.github.vlsergey.recommend4me.matrix.OnCard
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(WeightsOnCard::class.java)

/**
 * THE WEIGHTS OF THE ITEMS' FEATURES OF EVERY MODEL KEPT ON THE CARD FOR A WHOLE DESCENT, with their slopes and the two
 * running means of their moves (owner, 2026-12-12: "move it all to the card"): the one piece of a model's point that is
 * large — of ficbook's languages 226 000 features of an item by the rank 16, 145 million numbers of forty models, 579
 * MB — and every step of the descent sent it there and took its slopes back, while the moves themselves went over the
 * main memory on the processor. A measure of a minute of that descent: the moves 18 s, the products of the items'
 * features (the weights sent among them) 10 s, the slopes taken back some 6 s of what nothing told.
 *
 * Kept here, nothing of it crosses the bus between the steps: a portion's products read the weights here
 * ([ProductsOnCard.coordinates] as the search of the minima reads them, `pointThere`), write their slopes here, and the
 * move of every slot is one kernel of its own (`adam_move`). The other four pieces of a point — B and E of the values,
 * the biases, the pair's own weights — are thousands of numbers, and they go on as they were: sent from the main memory
 * at a step, moved by the processor.
 *
 * The rooms are one block of the card's memory, held while this lives ([close]) and asked for whole: the card without
 * room for them refuses, and the descent goes on as before, the weights sent at every step ([of]).
 */
@OnCard
internal class WeightsOnCard
private constructor(
    private val cublas: Cublas,
    private val kernels: CudaKernels,
    private val memory: CardMemory,
    /** How many models, and the numbers of one model's weights. */
    private val count: Int,
    private val each: Long,
) : AutoCloseable {
    /** The weights of every model and their slopes: what a portion's products read and write ([ProductsOnCard]). */
    val weights: Cublas.DeviceFloats = memory.floats(count * each)
    val slopes: Cublas.DeviceFloats = memory.floats(count * each)

    /** The running means of every number's slope and of its square, Adam's, kept between the steps. */
    private val mean: Cublas.DeviceFloats = memory.floats(count * each)
    private val square: Cublas.DeviceFloats = memory.floats(count * each)

    /** Which slots move at this step: a slot whose loss is no number a float holds does not. */
    private val moves: Cublas.DeviceBytes = memory.bytes(count.toLong() * Int.SIZE_BYTES)
    private val movesHost = IntArray(count)

    init {
        mean.zero(0, count * each)
        square.zero(0, count * each)
    }

    /** The weights of every model [aT] sent here, as the descent begins ([EnsemblePoint.aT]). */
    fun send(aT: Floats) = cublas.lock.withLock { weights.upload(aT, 0, 0, (count * each).toInt()) }

    /** The weights here taken into [aT], as the descent ends: what the fitting reads of the point. */
    fun bring(aT: Floats) = cublas.lock.withLock { weights.download(aT, 0, 0, (count * each).toInt()) }

    /**
     * Every number of the weights of the models whose loss of [losses] is a number a float holds moved by its slope
     * here, by the [size] of this step (the rate with the means' starting bias taken out, as [Adam] takes it) and the
     * two running means here: one kernel of them all.
     */
    fun move(losses: FloatArray, size: Float, beta1: Float, beta2: Float, epsilon: Float) {
        for (model in 0 until count) movesHost[model] = if (losses[model].isFinite()) 1 else 0
        cublas.lock.withLock {
            moves.upload(movesHost)
            kernels.launch(
                "adam_move",
                count * each,
                count * each,
                each,
                moves,
                weights,
                slopes,
                mean,
                square,
                size,
                beta1,
                beta2,
                epsilon,
            )
        }
    }

    override fun close() = memory.close()

    companion object {
        /**
         * The weights of [count] models of [numbers] numbers each kept on the card [cublas] for a descent; null — and
         * the descent sends them at every step, as it did — when there is no card, no kernels of the features, or no
         * room on it for all four arrays.
         */
        fun of(cublas: Cublas?, count: Int, numbers: Long): WeightsOnCard? = cublas?.let { c ->
            FeatureKernels.of(c)?.let { kernels ->
                val asked = ARRAYS * count * numbers * Float.SIZE_BYTES + count.toLong() * Int.SIZE_BYTES
                val room = runCatching { c.lock.withLock { c.memory(asked, asked) } }.getOrNull()
                if (room == null)
                    log.info(
                        "the weights of {} models of {} numbers, {} bytes, stay in the main memory: the card " +
                            "has no room for them",
                        count,
                        numbers,
                        asked,
                    )
                room?.let { made(c, kernels, it, count, numbers) }
            }
        }

        /** The weights of [count] models of [numbers] each in the [room] of the card [c]; null when it has no room. */
        private fun made(
            c: Cublas,
            kernels: CudaKernels,
            room: CardMemory,
            count: Int,
            numbers: Long,
        ): WeightsOnCard? =
            try {
                c.lock.withLock { WeightsOnCard(c, kernels, room, count, numbers) }
            } catch (e: NoCardRoom) {
                room.close()
                log.info("the weights of the descent stay in the main memory: {}", e.message)
                null
            }

        /** The arrays of every weight kept here: the weight, its slope and the two running means of its moves. */
        private const val ARRAYS = 4
    }
}
