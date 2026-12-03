@file:OnCard

package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.HalfMatrix
import io.github.vlsergey.recommend4me.matrix.OnCard
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CardRows::class.java)

/**
 * The rows of the block [name] of the works' inputs put on the [card], under its lock ([Gathered]); null when it has no
 * room — multiplied in the main memory then, said in the log.
 */
internal fun blockOnCard(card: Cublas, name: String, vectors: HalfMatrix, items: IntArray): CardRows? =
    card.lock.withLock { CardRows.put(card, vectors, items) }
        ?: null.also {
            log.warn(
                "no room on the card for {} vectors of {} numbers of {}: they are multiplied in the main memory",
                vectors.rows,
                vectors.cols,
                name,
            )
        }
