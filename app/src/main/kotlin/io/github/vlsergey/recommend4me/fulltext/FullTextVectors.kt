package io.github.vlsergey.recommend4me.fulltext

import java.nio.ByteBuffer
import kotlin.math.abs

/** A window of a text: its characters [from] until [to] in the text, and its vector. */
class TextWindow(val from: Int, val to: Int, val vector: FloatArray)

/**
 * THE FULL-TEXT VECTORS OF THE WINDOWS, what a search by meaning reads of every window of every chapter and of every
 * text searched by meaning ([io.github.vlsergey.recommend4me.part.FullTextVectorRepository]), whole
 * ([FullTextNearest]). Made as RaBitQ makes its codes (Gao and Long, SIGMOD 2024; Lucene's and Elasticsearch's BBQ): a
 * window's vector less the centre of its site and kind ([FullTextCentres]), turned by the rotation
 * ([FullTextCentre.turned]), of every number whether it is above nought — a bit a number, 128 bytes a window of bge-m3
 * —, and the window's own factor its closeness is scaled by (RaBitQ's; in half precision). A line's vector turned
 * alike, less the same centre, in 4 bits a number — 16 levels evenly from its least to its most —, held against them by
 * counting bits (`popcount`): of every bit of the line's levels, the bits it shares with the window's; the windows of
 * every centre made one measure of closeness ([Query.score]). Measured on 85 retellings among 129 250 windows (owner,
 * 2026-11-25), the chapter of the answer among the first 100 70 times, among the first 300 81 — of the vectors
 * themselves 67 and 79; not turned 66 and 78, turned by a Hadamard transform of random signs 67 and 80; not less the
 * centre 63 and 77; of the 256 leading directions 59 and 73; of a product quantization of 64 bytes 51 and 72.
 *
 * Kept of a text as one value: the words of 64 bits of a window's bits, how many windows, then of every window its
 * characters, its factor and its bits. Kept of another format before, a text's full-text vectors are made anew by the
 * migration of its file that brings the new.
 */
object FullTextVectors {
    /** The full-text vectors of the [windows] of a text by the [centre], as kept. */
    fun pack(windows: List<TextWindow>, centre: FullTextCentre): ByteArray {
        val words = wordsOf(windows.firstOrNull()?.vector?.size ?: 0)
        val out = ByteBuffer.allocate(HEAD + windows.size * (WINDOW_HEAD + words * Long.SIZE_BYTES))
        out.putInt(words).putInt(windows.size)
        windows.forEach { w ->
            val turned = centre.turned(w.vector)
            out.putInt(w.from).putInt(w.to).putShort(java.lang.Float.floatToFloat16(factorOf(turned)))
            val bits = LongArray(words)
            for (i in turned.indices) if (turned[i] > 0)
                bits[i / Long.SIZE_BITS] = bits[i / Long.SIZE_BITS] or (1L shl (i % Long.SIZE_BITS))
            bits.forEach(out::putLong)
        }
        return out.array()
    }

    /**
     * The factor a window's product with its signs is made its product with the line by: its square length from the
     * centre over the sum of the sizes of its numbers turned — RaBitQ's length over the product of the window with its
     * signs. Of the centre's spread alike for every window (0.70 / 0.798 √d), the closeness of the pairs nearer than
     * 0.6 erred 12 % more (2026-12-16: 0.0177 of 0.0155, ao3, fanfics.me, ficbook, 4 000 windows each).
     */
    private fun factorOf(turned: FloatArray): Float {
        var squares = 0f
        var sizes = 0f
        for (x in turned) {
            squares += x * x
            sizes += abs(x)
        }
        return if (sizes > 0f) squares / sizes else 0f
    }

    /**
     * Whether [packed] is of the format the [query] reads: of as many words of bits a window, as long as its windows
     * take — of no window, any. A value of a format before, or of another encoder's vectors, is not — its text waits
     * for its stage to make it anew ([io.github.vlsergey.recommend4me.part.ChapterEncoding]); read as one, it reads
     * beyond its end.
     */
    fun readable(packed: ByteArray, query: Query): Boolean {
        if (packed.size < HEAD) return false
        val buffer = ByteBuffer.wrap(packed)
        val words = buffer.getInt(0)
        val count = buffer.getInt(Int.SIZE_BYTES)
        return (words == query.words || count == 0) &&
            count >= 0 &&
            packed.size == HEAD + count * (WINDOW_HEAD + words * Long.SIZE_BYTES)
    }

    /** Every window of the text kept as [packed]: its characters, and where its bits begin in [packed]. */
    inline fun forEachWindow(packed: ByteArray, action: (from: Int, to: Int, at: Int) -> Unit) {
        val buffer = ByteBuffer.wrap(packed)
        val words = buffer.getInt(0)
        val count = buffer.getInt(Int.SIZE_BYTES)
        var at = HEAD
        repeat(count) {
            action(buffer.getInt(at), buffer.getInt(at + Int.SIZE_BYTES), at + WINDOW_HEAD)
            at += WINDOW_HEAD + words * Long.SIZE_BYTES
        }
    }

    /**
     * A line's vector [q] as it is held against the full-text vectors of the [centre]: less it and turned, in 4 bits a
     * number — of every bit of the levels, the numbers whose level has it ([Query.planes]).
     */
    fun query(q: FloatArray, centre: FullTextCentre): Query {
        val turned = centre.turned(q)
        val least = turned.min()
        val step = ((turned.max() - least) / (LEVELS - 1)).takeIf { it > 0f } ?: 1f
        val words = wordsOf(turned.size)
        val planes = Array(BITS) { LongArray(words) }
        var levels = 0L
        for (i in turned.indices) {
            val level = Math.round((turned[i] - least) / step)
            levels += level
            for (b in 0 until BITS) if ((level shr b) and 1 == 1)
                planes[b][i / Long.SIZE_BITS] = planes[b][i / Long.SIZE_BITS] or (1L shl (i % Long.SIZE_BITS))
        }
        val sum = turned.size * least + levels * step
        return Query(planes, least, step, Closeness(centre.dot(q), sum))
    }

    /**
     * How a window's sum of the line at its bits is made its closeness to the line, of every centre one measure
     * (RaBitQ's estimate): the line's product with the window, of the centre the window is less — the [atCentre] the
     * line's with the centre itself, and the line's less the centre with the window's less it, of its signs: the
     * product with the signs, twice the sum at the bits less the [sum] of all, times the window's own factor
     * ([factorOf]).
     */
    class Closeness(private val atCentre: Float, private val sum: Float) {
        fun of(atBits: Float, factor: Float): Float = atCentre + factor * (2 * atBits - sum)
    }

    /**
     * A line as it is held against the full-text vectors ([query]): of a window, the sum of the line's numbers at the
     * window's bits — every number its level times the [step] above the [least] —, its closeness to the line as told by
     * the window's centre ([Closeness]).
     */
    class Query(
        private val planes: Array<LongArray>,
        private val least: Float,
        private val step: Float,
        private val closeness: Closeness,
    ) {
        /** The words of 64 bits of a window's bits it reads. */
        val words
            get() = planes[0].size

        /** The score of the window whose bits begin at [at] of [packed]: the higher, the nearer. */
        fun score(packed: ByteArray, at: Int): Float {
            val buffer = ByteBuffer.wrap(packed)
            var count = 0
            var levels = 0L
            for (k in planes[0].indices) {
                val bits = buffer.getLong(at + k * Long.SIZE_BYTES)
                count += java.lang.Long.bitCount(bits)
                for (b in planes.indices) levels += java.lang.Long.bitCount(bits and planes[b][k]).toLong() shl b
            }
            val factor = java.lang.Float.float16ToFloat(buffer.getShort(at - Short.SIZE_BYTES))
            return closeness.of(count * least + levels * step, factor)
        }
    }

    private fun wordsOf(numbers: Int) = (numbers + Long.SIZE_BITS - 1) / Long.SIZE_BITS

    /** The bytes before the windows: a window's words of bits, how many windows. */
    const val HEAD = 2 * Int.SIZE_BYTES

    /** The bytes of a window before its bits: its characters from and until, its factor. */
    const val WINDOW_HEAD = 2 * Int.SIZE_BYTES + Short.SIZE_BYTES

    /** The bits of a number of the line, and its levels. */
    private const val BITS = 4
    private const val LEVELS = 1 shl BITS
}
