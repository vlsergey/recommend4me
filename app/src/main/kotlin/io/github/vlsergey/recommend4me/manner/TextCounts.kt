package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.part.WordCount
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * WHAT A TEXT IS MADE OF, a part of its manner beside its top of words (owner, 2026-12-02: "measure the share of the
 * line breaks, the spaces and the punctuation in the text, and put it in the manners"; "replace the histogram with the
 * counters"): how many words it has, as a site item's text counts them ([WordCount]), how many characters, and of them
 * the letters and digits, the punctuation, the spaces, the line breaks and the rest ([CharClasses]). Of a text counted,
 * or of texts summed — an author's, a series' — by adding; kept after the top's words ([WordTop.pack]), [SIZE] bytes.
 * Measured on the books' texts: the words to a character of an author's other texts told a work's of an author the
 * model of sizes never saw by 8 % better than the author's id, and a known author's by 3.5 % worse.
 */
class TextCounts(
    val words: Long,
    val chars: Long,
    val letters: Long,
    val punctuation: Long,
    val spaces: Long,
    val breaks: Long,
    val other: Long,
) {
    /** Every count, in the order kept. */
    private fun all() = longArrayOf(words, chars, letters, punctuation, spaces, breaks, other)

    /** These and [other] counted together, the [other] taken [times] times: once, or taken away by -1. */
    fun plus(other: TextCounts, times: Long = 1): TextCounts {
        val a = all()
        val b = other.all()
        return of(LongArray(a.size) { a[it] + b[it] * times })
    }

    /** The counts as kept apart from a top: [SIZE] bytes, little-endian ([write]). */
    fun pack(): ByteArray = ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN).also(::write).array()

    /** The counts written to [out], in their order. */
    fun write(out: ByteBuffer) {
        all().forEach { out.putLong(it) }
    }

    companion object {
        /** How many counts are kept. */
        private const val COUNTS = 7

        /** The bytes kept. */
        const val SIZE = COUNTS * Long.SIZE_BYTES

        /** No text. */
        val NONE = TextCounts(0, 0, 0, 0, 0, 0, 0)

        /** The counts of [v], in the order they are kept. */
        private fun of(v: LongArray): TextCounts {
            val n = v.iterator()
            return TextCounts(n.next(), n.next(), n.next(), n.next(), n.next(), n.next(), n.next())
        }

        /** The counts of the [text]: its words, its characters by their classes. */
        fun of(text: String): TextCounts {
            val classes = CharClasses.of(text)
            return of(WordCount.of(text).toLong(), text.length.toLong()) { classes[it].toLong() }
        }

        /**
         * The counts of a text of the [words] and the [chars], of the count of every class of its characters by its
         * place in [CharClasses.NAMES] ([classes]): as an item's text is counted apart.
         */
        fun of(words: Long, chars: Long, classes: (Int) -> Long): TextCounts {
            fun sum(names: List<String>) = names.sumOf { classes(CharClasses.NAMES.indexOf(it)) }
            return TextCounts(words, chars, sum(LETTERS), sum(PUNCTUATION), sum(SPACES), sum(BREAKS), sum(OTHER))
        }

        /** The counts of the [texts] together. */
        fun of(texts: List<String>): TextCounts = texts.fold(NONE) { sum, text -> sum.plus(of(text)) }

        /** The counts kept apart from a top ([pack]). */
        fun unpack(bytes: ByteArray): TextCounts = read(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))

        /** The counts read of [input], where [write] wrote them. */
        fun read(input: ByteBuffer): TextCounts = of(LongArray(COUNTS) { input.getLong() })

        /** The classes of the characters every count sums ([CharClasses.NAMES]). */
        private val LETTERS = listOf("letters1", "letters2", "letters3")
        private val PUNCTUATION = listOf("punctuation1", "punctuation2")
        private val SPACES = listOf("spaces")
        private val BREAKS = listOf("breaks")
        private val OTHER = listOf("other")
    }
}
