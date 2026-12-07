package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.PriorityQueue
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ReadOptions
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(LanguageTops::class.java)

/**
 * THE WORDS OF EVERY LANGUAGE OF A CONTENT TYPE'S WORKS ([MannerTops]): of a language, the hash of a word → its count
 * over the tops of the language's works (`[language] 0 [hash]`, the hash nought their total), changed as a work's top
 * is ([count]) — by RocksDB's own addition, nothing read, however many works the language has —; and the language's own
 * top made of them (`[language]`, [make]), what the model reads ([top]).
 */
class LanguageTops internal constructor(private val db: RocksDB, private val family: ColumnFamilyHandle) {

    /** The counts of the [language] changed by the words of the [top], [times] times: added, or taken by -1. */
    internal fun count(batch: WriteBatch, language: String, top: WordTop, times: Int) {
        batch.merge(family, countKey(language, TOTAL), long(top.total * times))
        for (k in 0 until top.size) batch.merge(
            family,
            countKey(language, top.hashes[k]),
            long(top.counts[k].toLong() * times),
        )
    }

    /**
     * Whether a language counted has no top made of its counts yet: of every language its first key read alone, the
     * cursor sent past its keys at once.
     */
    fun unmade(): Boolean {
        db.newIterator(family).use { cursor ->
            cursor.seekToFirst()
            while (cursor.isValid) {
                val key = cursor.key()
                val at = key.indexOf(SEPARATOR)
                // A language's own top sorts before its counts: a language whose first key is a count has none
                if (at >= 0) return true
                cursor.seek(key + PAST)
            }
        }
        return false
    }

    /**
     * The top of every language that has one, as last made of its counts: of every language its first key read alone —
     * its own top, sorting before its counts —, the cursor sent past its keys at once.
     */
    fun all(): Map<String, WordTop> {
        val out = HashMap<String, WordTop>()
        db.newIterator(family).use { cursor ->
            cursor.seekToFirst()
            while (cursor.isValid) {
                val key = cursor.key()
                if (key.indexOf(SEPARATOR) < 0) out[String(key)] = WordTop.unpack(cursor.value())
                cursor.seek(key + PAST)
            }
        }
        return out
    }

    /** The top of the [language], as last made of its counts ([make]); none before. */
    fun top(language: String): WordTop? = db.get(family, language.toByteArray())?.let(WordTop::unpack)

    /**
     * The top of every language made of its counts — the [most] words of the greatest counts — and kept: every count of
     * the type read in one pass of its keys, by the queue alone ([reads]). The words kept of every language.
     */
    fun make(reads: WholeReads, most: Int): Map<String, Int> {
        reads.check("every count of every word of every language")
        val keys = db.getProperty(family, "rocksdb.estimate-num-keys").toLongOrNull() ?: 0L
        val progress = LoggedProgress(log, "the tops of the languages made of the counts of their words", keys)
        val counted = Counted(most)
        ReadOptions().setFillCache(false).use { read ->
            db.newIterator(family, read).use { cursor ->
                cursor.seekToFirst()
                while (cursor.isValid) {
                    val key = cursor.key()
                    val at = key.indexOf(SEPARATOR)
                    // A language's own top, the key of its name alone: made of the counts, not read
                    if (at >= 0)
                        counted.add(
                            String(key, 0, at),
                            ByteBuffer.wrap(key, at + 1, Long.SIZE_BYTES).getLong(),
                            long(cursor.value()),
                        )
                    progress.advance()
                    cursor.next()
                }
            }
        }
        counted.ended()
        progress.ended()
        return counted.made
    }

    /**
     * The counts of the languages read one after another — every language's keys one run —, of each the [most] words of
     * the greatest counts and the total kept as its top as its run ends.
     */
    private inner class Counted(private val most: Int) {
        /** Of every language whose top was made, how many words it keeps. */
        val made = HashMap<String, Int>()
        private var language: String? = null
        private var total = 0L
        private val greatest = PriorityQueue<Pair<Long, Long>>(compareBy { it.second })

        /** The [count] of the word of the [hash] of the [language] read: of another language, the last one's kept. */
        fun add(language: String, hash: Long, count: Long) {
            if (language != this.language) {
                ended()
                this.language = language
            }
            if (hash == TOTAL) total = count
            else if (count > 0) {
                greatest += hash to count
                if (greatest.size > most) greatest.poll()
            }
        }

        /** The top of the language read last kept. */
        fun ended() {
            val of = language ?: return
            val sorted = greatest.sortedBy { it.first }
            val top =
                WordTop(
                    total,
                    LongArray(sorted.size) { sorted[it].first },
                    IntArray(sorted.size) { sorted[it].second.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() },
                )
            db.put(family, of.toByteArray(), top.pack())
            made[of] = sorted.size
            greatest.clear()
            total = 0
            language = null
        }
    }

    companion object {
        /**
         * The words a language's top keeps (owner, 2026-12-01): its first hundred are what the model reads by, the rest
         * tell where a word the language uses less stands ([LanguageShifts]).
         */
        const val WORDS = 1000

        /** The hash the total of a language's words is counted by: no word's, but once in 2^64. */
        private const val TOTAL = 0L

        private const val SEPARATOR: Byte = 0

        /** After every key of a language: its name, then a byte above the separator. */
        private const val PAST: Byte = 1

        private fun countKey(language: String, hash: Long): ByteArray =
            language.toByteArray() + SEPARATOR + ByteBuffer.allocate(Long.SIZE_BYTES).putLong(hash).array()

        /** A number as RocksDB's addition reads it: eight bytes, little-endian. */
        private fun long(value: Long): ByteArray =
            ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()

        private fun long(bytes: ByteArray): Long = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getLong()
    }
}
