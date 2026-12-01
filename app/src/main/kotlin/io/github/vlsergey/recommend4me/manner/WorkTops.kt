package io.github.vlsergey.recommend4me.manner

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions

/** What a work's top was made of: the [language] the work is in, and the [textHash] of the texts it was counted of. */
data class TopMade(val language: String, val textHash: String)

/** A work's top as kept: what it was made of, and the top. */
class KeptTop(val made: TopMade, val top: WordTop)

/**
 * THE TOPS OF THE WORKS ([MannerTops]): every one by the work's number and its language — `[work][language]` → the hash
 * of the texts it was counted of and the top —, a work's read by its number alone (the first key from it), the tops of
 * a set of works by their numbers in their order, one cursor going forward; the counts of the [languages] changed as a
 * top is.
 */
class WorkTops
internal constructor(
    private val db: RocksDB,
    private val family: ColumnFamilyHandle,
    private val languages: LanguageTops,
) {

    /** The tops of the [works] that have one, by their numbers. */
    fun of(works: Collection<Long>): Map<Long, KeptTop> {
        val out = HashMap<Long, KeptTop>()
        db.newIterator(family).use { cursor ->
            works.distinct().sorted().forEach { work ->
                val prefix = number(work)
                cursor.seek(prefix)
                if (cursor.isValid && starts(cursor.key(), prefix)) {
                    val language = String(cursor.key(), Long.SIZE_BYTES, cursor.key().size - Long.SIZE_BYTES)
                    out[work] = unpack(language, cursor.value())
                }
            }
        }
        return out
    }

    /**
     * The top of the [work] kept as made of [made] — none of both: taken away —, the counts of the languages it was and
     * is of changed by it.
     */
    fun write(work: Long, made: TopMade?, top: WordTop?) {
        val before = of(listOf(work))[work]
        WriteBatch().use { batch ->
            if (before != null) {
                batch.delete(family, key(work, before.made.language))
                languages.count(batch, before.made.language, before.top, -1)
            }
            if (made != null && top != null) {
                batch.put(family, key(work, made.language), pack(made.textHash, top))
                languages.count(batch, made.language, top, 1)
            }
            WriteOptions().use { db.write(it, batch) }
        }
    }

    private companion object {
        fun number(work: Long): ByteArray = ByteBuffer.allocate(Long.SIZE_BYTES).putLong(work).array()

        fun key(work: Long, language: String) = number(work) + language.toByteArray()

        fun starts(key: ByteArray, prefix: ByteArray) =
            key.size >= prefix.size && prefix.indices.all { key[it] == prefix[it] }

        fun pack(textHash: String, top: WordTop): ByteArray =
            ByteArrayOutputStream()
                .also { out ->
                    DataOutputStream(out).use {
                        it.writeUTF(textHash)
                        it.write(top.pack())
                    }
                }
                .toByteArray()

        fun unpack(language: String, bytes: ByteArray): KeptTop {
            val input = ByteArrayInputStream(bytes)
            val hash = DataInputStream(input).readUTF()
            return KeptTop(TopMade(language, hash), WordTop.unpack(bytes, bytes.size - input.available()))
        }
    }
}
