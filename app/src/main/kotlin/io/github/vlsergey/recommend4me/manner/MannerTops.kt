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
 * THE TOPS OF THE WORDS OF A CONTENT TYPE'S TEXTS ([WordTop]), kept by RocksDB in the type's folder ([FOLDER]) (owner,
 * 2026-12-01: "[id][language] -> [top]"; 2026-12-07: of the sites' items, not of the normalized works): two kinds of
 * keys, each in a family of its own —
 * - of a site's item, its source and its number → its top with its language ([items]): an item's top by its key, the
 *   tops of a set of items — a work's, an author's, a series' — in the order of their keys, every top of the type in
 *   one pass along the disk;
 * - of a language, the hash of a word → its count over the tops of the language's items ([languages]), added to and
 *   taken from by RocksDB's own addition as an item's top changes, nothing read; and the top of the language made of
 *   them.
 */
class MannerTops(folder: Path) : AutoCloseable {
    private val handles = ArrayList<ColumnFamilyHandle>()
    private val adding = UInt64AddOperator()
    private val options = DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true)
    private val defaults = ColumnFamilyOptions()
    // An item's top kept in the tables beside its key, as RocksDB keeps them in the order of the keys: a pass over
    // every top of a type reads the disk in a row (2026-12-07, 657 thousand tops: 21 s so; 280 s of their values kept
    // apart from the keys in BlobDB's files, in the order they were written)
    private val topOptions = ColumnFamilyOptions().setCompressionType(CompressionType.ZSTD_COMPRESSION)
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
                    ColumnFamilyDescriptor(ITEM_FAMILY.toByteArray(), topOptions),
                    ColumnFamilyDescriptor(LANGUAGE_FAMILY.toByteArray(), countOptions),
                ),
                handles,
            )
    }

    /** The counts of the words of every language, and the top of each made of them. */
    val languages = LanguageTops(db, handles[2])

    /** The tops of the sites' items, each with its language. */
    val items = ItemTops(db, handles[1], languages)

    /**
     * Whether what the [mark] tells of was made as this version makes it — the tops of every item ([ITEMS]), of every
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

        /** The marks of what was made as this version makes it: the tops of every item, of every group. */
        const val ITEMS = "items:1"
        const val GROUPS = "groups:2"

        private const val ITEM_FAMILY = "items"
        private const val LANGUAGE_FAMILY = "languages"
        private const val MARKS = "made:"
    }
}
