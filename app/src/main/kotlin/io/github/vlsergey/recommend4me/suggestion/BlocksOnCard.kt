@file:OnCard

package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.HalfMatrix
import io.github.vlsergey.recommend4me.matrix.NoCardRoom
import io.github.vlsergey.recommend4me.matrix.OnCard
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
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

/** Send the database's bytes once. Only the unpacked rows and item numbers stay on the card. */
@OnCard
internal object PackedOnCard {
    private var compiledFor: Cublas? = null
    private var compiled: CudaKernels? = null

    @Synchronized
    private fun kernels(card: Cublas): CudaKernels? {
        if (compiledFor !== card) {
            val source = PackedOnCard::class.java.getResource("packed-texts.cu")!!.readText()
            compiled = card.kernels(source, listOf("unpack_texts"))
            compiledFor = card
        }
        return compiled
    }

    /** No room for the temporary packed copy or no compiler: the host rows are still available. */
    fun put(card: Cublas, rows: List<ByteArray>, dim: Int, items: IntArray, decoded: HalfMatrix): CardRows? =
        card.lock.withLock {
            val kernels = kernels(card) ?: return null
            val n = rows.size.toLong() * dim
            val packed = rows.size.toLong() * (dim + Short.SIZE_BYTES)
            val size = packed + n * Short.SIZE_BYTES + items.size.toLong() * Int.SIZE_BYTES
            val memory = runCatching { card.memory(size, size) }.getOrNull() ?: return null
            var kept = false
            try {
                val vectors = memory.bytes(n * Short.SIZE_BYTES)
                val ids = memory.bytes(items.size.toLong() * Int.SIZE_BYTES).also { it.upload(items) }
                val src = memory.bytes(packed)
                val host = memory.pinned(packed)
                rows.forEachIndexed { i, bytes ->
                    MemorySegment.copy(
                        bytes,
                        0,
                        host.segment,
                        ValueLayout.JAVA_BYTE,
                        i.toLong() * bytes.size,
                        bytes.size,
                    )
                }
                src.upload(host, packed)
                memory.free(host)
                kernels.launch("unpack_texts", n, n, dim, src, vectors)
                memory.free(src)
                vectors.download(decoded, n * Short.SIZE_BYTES)
                CardRows(card, memory, vectors, ids, items.size, dim).also { kept = true }
            } catch (_: NoCardRoom) {
                null
            } finally {
                if (!kept) memory.close()
            }
        }
}
