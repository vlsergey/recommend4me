package io.github.vlsergey.recommend4me.manner

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * HOW LONG THE WORDS OF A TEXT ARE, a part of its manner beside its top of words (owner, 2026-12-02: "add to the manner
 * the distribution of the lengths of the words from 1 to 20 letters, normalized to 255, that is plus 20 bytes"; "and 4
 * bytes the number of the words counted"; "not the number of the words, but the number 255 stands for"; "from 1 to 19,
 * and the last 20+"): of every length of 1 to 19 letters, and of 20 or more ([LONGEST]), how many of the words are of
 * it, as bytes read unsigned ([bytes]), the most frequent length [MOST] and every other in proportion to it — the long
 * words, of a share of a few in a thousand each, kept apart from nought —, and how many words the most frequent length
 * counted ([most]): of every length its count, [count]. Kept after the top's words ([WordTop.pack]), [SIZE] bytes.
 */
class WordLengths(val bytes: ByteArray, val most: Int) {
    init {
        require(bytes.size == LONGEST) { "${bytes.size} lengths" }
    }

    /** How many words are of the length by its [place] from nought: the count [MOST] stands for, in proportion. */
    fun count(place: Int): Double = (bytes[place].toInt() and BYTE).toDouble() / MOST * most

    /** Of every length of 1 to [LONGEST] letters, by its place from nought, the share of the words of it. */
    fun shares(): DoubleArray {
        val sum = bytes.sumOf { it.toInt() and BYTE }.coerceAtLeast(1).toDouble()
        return DoubleArray(LONGEST) { (bytes[it].toInt() and BYTE) / sum }
    }

    /** The lengths as kept apart from a top: [SIZE] bytes, little-endian ([write]). */
    fun pack(): ByteArray = ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN).also(::write).array()

    /** The lengths written to [out]: the bytes, then the count of the most frequent length. */
    fun write(out: ByteBuffer) {
        out.put(bytes).putInt(most)
    }

    companion object {
        /** The lengths told apart: of 1 to 19 letters, the last of every word of 20 or more. */
        const val LONGEST = 20

        /** The byte the most frequent length is kept as. */
        const val MOST = 255

        /** The bytes kept: of every length one, and the count of the most frequent length. */
        const val SIZE = LONGEST + Int.SIZE_BYTES

        private const val BYTE = 0xFF

        /** The place of a word of the [word]'s letters among the lengths: its letters alone, the last of more. */
        fun place(word: String): Int = word.count(Char::isLetter).coerceIn(1, LONGEST) - 1

        /** The lengths of the words counted of every length by its place ([counts]); none of no word. */
        fun of(counts: DoubleArray): WordLengths? {
            val most = counts.max()
            if (most <= 0) return null
            return WordLengths(
                ByteArray(LONGEST) { (counts[it] / most * MOST).roundToInt().toByte() },
                most.roundToInt().coerceAtLeast(1),
            )
        }

        /** The lengths kept apart from a top ([pack]). */
        fun unpack(bytes: ByteArray): WordLengths = read(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))

        /** The lengths read of [input], where [write] wrote them. */
        fun read(input: ByteBuffer): WordLengths {
            val bytes = ByteArray(LONGEST)
            input.get(bytes)
            return WordLengths(bytes, input.getInt())
        }
    }
}

/**
 * THE SUM OF THE LENGTHS OF THE WORDS OF MANY TEXTS ([WordLengths]): of every text added, how many of its words are of
 * every length ([WordLengths.count]), the lengths of all of them at the end ([lengths]).
 */
class LengthSums {
    private val counts = DoubleArray(WordLengths.LONGEST)

    /** The [lengths] added [times] times: once, or taken away by -1. */
    fun add(lengths: WordLengths, times: Int = 1) {
        for (k in counts.indices) counts[k] += lengths.count(k) * times
    }

    /** The lengths of every text added; none of no word. */
    fun lengths(): WordLengths? = WordLengths.of(DoubleArray(counts.size) { counts[it].coerceAtLeast(0.0) })
}
