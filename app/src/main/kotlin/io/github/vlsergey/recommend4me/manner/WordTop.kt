package io.github.vlsergey.recommend4me.manner

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A TOP OF WORDS (owner, 2026-12-01: "take the text, go through it, put word -> count in a hash map, take the 1000 most
 * popular"): of a text, or of the texts of an author, a series, a language summed, every word by its [hashes] — a word
 * is the 64-bit hash of its letters ([WordHash]), no dictionary — ascending, each with its count, and how many words
 * the texts have in all ([total]); of a text counted, or of texts summed, how long its words are ([lengths]: none of a
 * top kept before they were counted, nor of a language's). Kept as it lies in the memory ([pack]): a header, two arrays
 * of numbers of a fixed width and the lengths, read back by copying them ([unpack]); summed by merging the sorted
 * arrays, or many at once in a table of the hashes ([WordSums]).
 */
class WordTop(val total: Long, val hashes: LongArray, val counts: IntArray, val lengths: WordLengths? = null) {
    init {
        require(hashes.size == counts.size) { "${hashes.size} hashes, ${counts.size} counts" }
    }

    val size: Int
        get() = hashes.size

    /** The count of the word of the [hash]; nought of a word not in the top. */
    fun count(hash: Long): Int {
        val at = hashes.binarySearch(hash)
        return if (at >= 0) counts[at] else 0
    }

    /** The share of the word of the [hash] among every word of the texts; nought of none. */
    fun share(hash: Long): Double = if (total == 0L) 0.0 else count(hash).toDouble() / total

    /** The [most] words of the greatest counts, by their hashes, the greatest first. */
    fun first(most: Int): LongArray =
        hashes.indices
            .sortedWith(compareByDescending<Int> { counts[it] }.thenBy { hashes[it] })
            .take(most)
            .map { hashes[it] }
            .toLongArray()

    /** The top as kept: the total, the size, the hashes, the counts, of a fixed width, little-endian; the lengths. */
    fun pack(): ByteArray {
        val out =
            ByteBuffer.allocate(HEADER + size * ENTRY + (if (lengths == null) 0 else WordLengths.SIZE))
                .order(ByteOrder.LITTLE_ENDIAN)
        out.putLong(total).putInt(size)
        out.asLongBuffer().put(hashes)
        out.position(HEADER + size * Long.SIZE_BYTES)
        out.asIntBuffer().put(counts)
        out.position(HEADER + size * ENTRY)
        lengths?.write(out)
        return out.array()
    }

    companion object {
        /** The words a text's top keeps: its most frequent (owner, 2026-12-01). */
        const val WORDS = 1000

        private const val HEADER = Long.SIZE_BYTES + Int.SIZE_BYTES
        private const val ENTRY = Long.SIZE_BYTES + Int.SIZE_BYTES

        val NONE = WordTop(0, LongArray(0), IntArray(0))

        /** The top kept as [bytes] ([pack]), from [offset]. */
        fun unpack(bytes: ByteArray, offset: Int = 0): WordTop {
            val buffer = ByteBuffer.wrap(bytes, offset, bytes.size - offset).slice().order(ByteOrder.LITTLE_ENDIAN)
            val total = buffer.getLong()
            val size = buffer.getInt()
            val hashes = LongArray(size)
            val counts = IntArray(size)
            buffer.asLongBuffer().get(hashes)
            buffer.position(HEADER + size * Long.SIZE_BYTES)
            buffer.asIntBuffer().get(counts)
            // The lengths of the words after them; none of a top kept before they were counted
            buffer.position(HEADER + size * ENTRY)
            val lengths = if (buffer.remaining() >= WordLengths.SIZE) WordLengths.read(buffer) else null
            return WordTop(total, hashes, counts, lengths)
        }

        /**
         * The top of the [texts] of one work, its parts: every word counted ([TextWords]), those written with a capital
         * more than half the times they are met in them left out — a name, of a character or a place, tells what the
         * work is about rather than how it is written —, the [most] of the greatest counts kept, the total of every
         * word, and how long every word is ([WordLengths]). None of texts of no word.
         */
        fun of(texts: List<String>, most: Int = WORDS): WordTop? {
            val seen = HashMap<String, IntArray>()
            var total = 0L
            val lengths = DoubleArray(WordLengths.LONGEST)
            texts.forEach { text ->
                TextWords.forEach(text) { word, capital ->
                    total++
                    lengths[WordLengths.place(word)]++
                    val counts = seen.getOrPut(word) { IntArray(2) }
                    counts[0]++
                    if (capital) counts[1]++
                }
            }
            if (total == 0L) return null
            val kept =
                seen.entries
                    .filter { (_, c) -> c[1] * 2 <= c[0] }
                    .sortedWith(compareByDescending<Map.Entry<String, IntArray>> { it.value[0] }.thenBy { it.key })
                    .take(most)
                    .map { WordHash.of(it.key) to it.value[0] }
                    .sortedBy { it.first }
            return WordTop(
                total,
                LongArray(kept.size) { kept[it].first },
                IntArray(kept.size) { kept[it].second },
                WordLengths.of(lengths),
            )
        }
    }
}

/**
 * THE NUMBER OF A WORD: the 64-bit hash of its letters, as a top keeps it ([WordTop]) — no dictionary of the words; of
 * the ten million words of a language, two alike once in some hundred thousand times.
 */
object WordHash {
    private const val OFFSET = -0x340d631b7bdddcdbL
    private const val PRIME = 0x100000001b3L
    private const val MIX1 = -0x40a7b892e31b1a47L
    private const val MIX2 = -0x3b314601e57a13adL
    private const val SHIFT = 33

    /** The hash of the [word]: FNV-1a over its characters, its bits mixed after (MurmurHash3's finalizer). */
    fun of(word: String): Long {
        var h = OFFSET
        for (c in word) {
            h = (h xor c.code.toLong()) * PRIME
        }
        h = (h xor (h ushr SHIFT)) * MIX1
        h = (h xor (h ushr SHIFT)) * MIX2
        return h xor (h ushr SHIFT)
    }
}

/**
 * THE SUM OF MANY TOPS OF WORDS ([WordTop]): every top added — its counts to those of its words, its total to the total
 * —, in an open-addressed table of the hashes, of numbers alone; one top of every word counted at the end ([top]), its
 * counts, the greatest first if [most] is told, cut there.
 */
class WordSums {
    private var keys = LongArray(INITIAL)
    private var values = LongArray(INITIAL)
    private var used = BooleanArray(INITIAL)
    private var size = 0
    private var total = 0L
    private val lengths = LengthSums()

    /** The [top] added [times] times: once, or taken away by -1; its lengths, of a top that has them. */
    fun add(top: WordTop, times: Int = 1) {
        total += top.total * times
        top.lengths?.let { lengths.add(it, times) }
        for (k in 0 until top.size) put(top.hashes[k], top.counts[k].toLong() * times)
    }

    private fun put(hash: Long, count: Long) {
        if ((size + 1) * 2 > keys.size) grow()
        var at = slot(hash, keys.size)
        while (used[at] && keys[at] != hash) at = (at + 1) and (keys.size - 1)
        if (!used[at]) {
            used[at] = true
            keys[at] = hash
            size++
        }
        values[at] += count
    }

    private fun grow() {
        val oldKeys = keys
        val oldValues = values
        val oldUsed = used
        keys = LongArray(oldKeys.size * 2)
        values = LongArray(oldKeys.size * 2)
        used = BooleanArray(oldKeys.size * 2)
        size = 0
        for (k in oldKeys.indices) if (oldUsed[k]) put(oldKeys[k], oldValues[k])
    }

    /**
     * The words summed of a count above nought, ascending by their hashes: the [most] of the greatest counts if told;
     * the lengths of the tops that had them.
     */
    fun top(most: Int = Int.MAX_VALUE): WordTop {
        val kept = (keys.indices).filter { used[it] && values[it] > 0 }
        val chosen =
            if (kept.size <= most) kept else kept.sortedWith(compareByDescending<Int> { values[it] }).take(most)
        val ordered = chosen.sortedBy { keys[it] }
        return WordTop(
            total.coerceAtLeast(0),
            LongArray(ordered.size) { keys[ordered[it]] },
            IntArray(ordered.size) { values[ordered[it]].coerceAtMost(Int.MAX_VALUE.toLong()).toInt() },
            lengths.lengths(),
        )
    }

    private companion object {
        const val INITIAL = 1 shl 12

        /** The slot of the [hash] in a table of the [size], a power of two: its bits are mixed already. */
        fun slot(hash: Long, size: Int) = (hash xor (hash ushr Int.SIZE_BITS)).toInt() and (size - 1)
    }
}
