package io.github.vlsergey.recommend4me.manner

import java.nio.file.Files
import java.nio.file.Path
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.CompressionType
import org.rocksdb.DBOptions
import org.rocksdb.RocksDB
import org.rocksdb.UInt64AddOperator

/**
 * THE TOPS OF THE WORDS OF A CONTENT TYPE'S WORKS ([WordTop]), kept by RocksDB in the type's folder ([FOLDER]) (owner,
 * 2026-12-01: "[id][language] -> [top]"): two kinds of keys, each in a family of its own —
 * - of a work, its number and its language → its top ([works]): a work's top by its number, the tops of a set of works
 *   — an author's, a series' — by their numbers in their order, the works of a language by the keys alone, the tops
 *   kept apart from the keys;
 * - of a language, the hash of a word → its count over the tops of the language's works ([languages]), added to and
 *   taken from by RocksDB's own addition as a work's top changes, nothing read; and the top of the language made of
 *   them.
 */
class MannerTops(folder: Path) : AutoCloseable {
    private val handles = ArrayList<ColumnFamilyHandle>()
    private val adding = UInt64AddOperator()
    private val options = DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true)
    private val defaults = ColumnFamilyOptions()
    // A work's top, a dozen kilobytes, kept apart from its key (RocksDB's integrated BlobDB): the keys of a pass over
    // a language's works read without their tops
    private val topOptions =
        ColumnFamilyOptions()
            .setCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setEnableBlobFiles(true)
            .setMinBlobSize(BLOB_LEAST)
            .setBlobCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setEnableBlobGarbageCollection(true)
    private val countOptions =
        ColumnFamilyOptions().setMergeOperator(adding).setCompressionType(CompressionType.ZSTD_COMPRESSION)
    private val db: RocksDB

    init {
        db =
            RocksDB.open(
                options,
                Files.createDirectories(folder.resolve(FOLDER)).toString(),
                listOf(
                    ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY, defaults),
                    ColumnFamilyDescriptor(WORK_FAMILY.toByteArray(), topOptions),
                    ColumnFamilyDescriptor(LANGUAGE_FAMILY.toByteArray(), countOptions),
                ),
                handles,
            )
    }

    /** The counts of the words of every language, and the top of each made of them. */
    val languages = LanguageTops(db, handles[2])

    /** The tops of the works, each with its language. */
    val works = WorkTops(db, handles[1], languages)

    /**
     * Whether what the [mark] tells of was made as this version makes it — the tops of every work ([WORKS]), of every
     * author and series ([GROUPS]): of none, it is to be made.
     */
    fun made(mark: String): Boolean = db.get(MARKS.toByteArray() + mark.toByteArray()) != null

    /** What the [mark] tells of told made as this version makes it, or planned to be over everything. */
    fun markMade(mark: String) = db.put(MARKS.toByteArray() + mark.toByteArray(), byteArrayOf())

    override fun close() {
        handles.forEach(ColumnFamilyHandle::close)
        db.close()
        listOf(options, defaults, topOptions, countOptions).forEach { it.close() }
        adding.close()
    }

    internal companion object {
        // RocksDB's own library loaded before anything of it is made: its addition the first, with the class
        init {
            RocksDB.loadLibrary()
        }

        /** The store's folder, in the content type's. */
        const val FOLDER = "manners"

        /** The marks of what was made as this version makes it: the tops of every work, of every group. */
        const val WORKS = "works:1"
        const val GROUPS = "groups:1"

        private const val WORK_FAMILY = "works"
        private const val LANGUAGE_FAMILY = "languages"
        private const val MARKS = "made:"

        /** The least value kept apart from its key: a top, not a count. */
        const val BLOB_LEAST = 256L
    }
}
