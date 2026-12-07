package db.dictionaries

import io.github.vlsergey.recommend4me.manner.MannerTops
import io.github.vlsergey.recommend4me.manner.WordTop
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.DBOptions
import org.rocksdb.Options
import org.rocksdb.ReadOptions
import org.rocksdb.RocksDB
import org.rocksdb.UInt64AddOperator
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V69__item_word_tops_cut::class.java)

/**
 * THE TOPS OF THE SITES' ITEMS CUT TO THE WORDS A TEXT'S TOP KEEPS NOW (owner, 2026-12-07: "keep 250 words in a work's
 * top"; [KEPT], of a thousand before): of every content type [types], every item's top kept in the store of the manners
 * read in one pass along the disk, one of more words cut to its most frequent — its total and what its text is made of
 * kept —, and the counts of every language's words counted anew of the tops cut, its own top taken away: the
 * application makes it anew of them, as of a language counted of no top. Broken off, it goes on: a top cut is not cut
 * again, and the counts are counted whole again. A migration of the application's own code, given the files it reads,
 * each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V69__item_word_tops_cut(private val types: List<TypeTexts>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { type ->
        val folder = type.folder.resolve(MannerTops.FOLDER)
        if (Files.isDirectory(folder)) cut(type.id, folder)
    }

    /** The tops of the store of the manners in [folder] cut, the counts of the languages counted anew of them. */
    private fun cut(typeId: String, folder: Path) {
        RocksDB.loadLibrary()
        val path = folder.toString()
        val names = Options().use { RocksDB.listColumnFamilies(it, path) }
        if (names.none { String(it) == ITEM_FAMILY }) return
        // The counts read as the application adds them: a count of many additions is one of the merge of them
        val adding = UInt64AddOperator()
        val options = names.map { name ->
            ColumnFamilyOptions().also { if (String(name) == LANGUAGE_FAMILY) it.setMergeOperator(adding) }
        }
        val handles = ArrayList<ColumnFamilyHandle>()
        val families = names.mapIndexed { k, name -> ColumnFamilyDescriptor(name, options[k]) }
        try {
            DBOptions().use { db ->
                RocksDB.open(db, path, families, handles).use { rocks ->
                    val sums = topsCut(typeId, rocks, handles.first { String(it.name) == ITEM_FAMILY })
                    handles.firstOrNull { String(it.name) == LANGUAGE_FAMILY }?.let { counted(rocks, it, sums) }
                    log.info("{}: the counts of the words of the languages counted anew: {}", typeId, sums.keys)
                }
            }
        } finally {
            handles.forEach(ColumnFamilyHandle::close)
            options.forEach(ColumnFamilyOptions::close)
            adding.close()
        }
    }

    /**
     * Every top of the [family] of more words than a text's top keeps cut, written as it is cut a portion at a time;
     * the words of every top, cut or not, summed by its language.
     */
    private fun topsCut(typeId: String, db: RocksDB, family: ColumnFamilyHandle): Map<String, Counts> {
        val keys = db.getProperty(family, "rocksdb.estimate-num-keys").toLongOrNull() ?: 0L
        val progress = LoggedProgress(log, "$typeId: the tops of the items cut", keys)
        val sums = HashMap<String, Counts>()
        var cut = 0
        Portions(db).use { out ->
            forEachKept(db, family) { key, value ->
                val input = ByteArrayInputStream(value)
                val data = DataInputStream(input)
                data.readUTF()
                val language = data.readUTF()
                val at = value.size - input.available()
                val kept = WordTop.unpack(value, at)
                val top = if (kept.size > KEPT) cutOf(kept) else kept
                if (top !== kept) {
                    out.put(family, key, value.copyOf(at) + top.pack())
                    cut++
                }
                if (language.isNotEmpty()) sums.getOrPut(language, ::Counts).add(top)
                progress.advance()
            }
        }
        progress.ended()
        log.info("{}: {} tops of the items cut to {} words", typeId, cut, KEPT)
        return sums
    }

    private companion object {
        /** The words an item's top keeps since this migration. */
        const val KEPT = 250

        /** The families of the items' tops and of the languages' counts. */
        const val ITEM_FAMILY = "items"
        const val LANGUAGE_FAMILY = "languages"

        /**
         * The keys of a language: its name — its top made of its counts —, then a nought, then a word's hash — its
         * count, the hash nought their total —; a byte above the nought sorts after them.
         */
        const val SEPARATOR: Byte = 0
        const val PAST: Byte = 1
        const val TOTAL = 0L

        /** The [top] cut to its [KEPT] words of the greatest counts: its total and its text's kept. */
        fun cutOf(top: WordTop): WordTop {
            val hashes = top.first(KEPT).sortedArray()
            return WordTop(top.total, hashes, IntArray(hashes.size) { top.count(hashes[it]) }, top.text)
        }

        /** Every key of the [family] and its value, in their order, read along the disk past its cache. */
        fun forEachKept(db: RocksDB, family: ColumnFamilyHandle, each: (ByteArray, ByteArray) -> Unit) =
            ReadOptions().setFillCache(false).use { read ->
                db.newIterator(family, read).use { cursor ->
                    cursor.seekToFirst()
                    while (cursor.isValid) {
                        each(cursor.key(), cursor.value())
                        cursor.next()
                    }
                }
            }

        /**
         * Every key of every language of the [family] deleted — its counts and its own top —, then its counts written
         * as the [sums] of its tops cut have them.
         */
        fun counted(db: RocksDB, family: ColumnFamilyHandle, sums: Map<String, Counts>) {
            db.newIterator(family).use { cursor ->
                cursor.seekToFirst()
                while (cursor.isValid) {
                    val key = cursor.key()
                    val at = key.indexOf(SEPARATOR)
                    val language = if (at >= 0) key.copyOf(at) else key
                    db.deleteRange(family, language, language + PAST)
                    cursor.seek(language + PAST)
                }
            }
            Portions(db).use { out ->
                sums.forEach { (language, counts) ->
                    out.put(family, countKey(language, TOTAL), long(counts.total))
                    counts.forEach { hash, count -> out.put(family, countKey(language, hash), long(count)) }
                }
            }
        }

        fun countKey(language: String, hash: Long): ByteArray =
            language.toByteArray() + SEPARATOR + ByteBuffer.allocate(Long.SIZE_BYTES).putLong(hash).array()

        /** A number as RocksDB's addition reads it: eight bytes, little-endian. */
        fun long(value: Long): ByteArray =
            ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()
    }
}

/** What a migration writes, a portion at a time: kept as each portion is full, and the last as it is closed. */
private class Portions(private val db: RocksDB) : AutoCloseable {
    private val batch = WriteBatch()
    private val write = WriteOptions()

    fun put(family: ColumnFamilyHandle, key: ByteArray, value: ByteArray) {
        batch.put(family, key, value)
        if (batch.count() >= PORTION) kept()
    }

    private fun kept() {
        db.write(write, batch)
        batch.clear()
    }

    override fun close() {
        kept()
        batch.close()
        write.close()
    }

    private companion object {
        /** The writes kept at once: memory, not meaning. */
        const val PORTION = 1000
    }
}

/**
 * THE COUNTS OF THE WORDS OF A LANGUAGE SUMMED OF ITS ITEMS' TOPS, as the store of the manners keeps them — of more
 * than an [Int] holds —, in an open-addressed table of the hashes, of numbers alone.
 */
private class Counts {
    private var keys = LongArray(INITIAL)
    private var values = LongArray(INITIAL)
    private var used = BooleanArray(INITIAL)
    private var size = 0

    /** The total of every word of the tops. */
    var total = 0L
        private set

    /** The words of the [top] added, and its total. */
    fun add(top: WordTop) {
        total += top.total
        for (k in 0 until top.size) put(top.hashes[k], top.counts[k].toLong())
    }

    /** Every word counted, by its hash, with its count. */
    fun forEach(each: (Long, Long) -> Unit) {
        for (k in keys.indices) if (used[k]) each(keys[k], values[k])
    }

    private fun put(hash: Long, count: Long) {
        if ((size + 1) * 2 > keys.size) grow()
        var at = (hash xor (hash ushr Int.SIZE_BITS)).toInt() and (keys.size - 1)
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

    private companion object {
        const val INITIAL = 1 shl 12
    }
}
