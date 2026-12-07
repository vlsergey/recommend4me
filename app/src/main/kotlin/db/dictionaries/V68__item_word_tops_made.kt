package db.dictionaries

import io.github.vlsergey.recommend4me.manner.MannerTops
import java.nio.file.Files
import java.nio.file.Path
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.DBOptions
import org.rocksdb.Options
import org.rocksdb.RocksDB
import org.rocksdb.UInt64AddOperator
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V68__item_word_tops_made::class.java)

/**
 * THE TOPS OF THE WORDS KEPT OF THE SITES' ITEMS, NOT OF THE NORMALIZED WORKS (owner, 2026-12-07: "the tops are to be
 * kept of the original work, not of the normalized one: different versions may have different values; so we migrate and
 * count anew"): of every content type [types], the tops of its normalized works taken away — their family of the store
 * of the manners dropped, the counts of the words of every language they were summed into deleted, the tops of the
 * languages made of them kept till the application makes them anew —, then every item's own text counted
 * ([ItemTopsCount]) and the type's tops told kept as this version keeps them, so that the stage of the manners does not
 * make them all again. Broken off, it goes on: the old tops are taken away once, an item counted is not counted again.
 * A migration of the application's own code, given the files it reads, each opened by it and closed before the
 * application opens it.
 */
@Suppress("ClassName")
class V68__item_word_tops_made(private val types: List<TypeTexts>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { type ->
        val folder = type.folder.resolve(MannerTops.FOLDER)
        if (Files.isDirectory(folder)) workTopsTaken(type.id, folder)
        ItemTopsCount.count(type) { tops -> tops.markMade(MannerTops.ITEMS) }
    }

    /**
     * The tops of the normalized works of the store of the manners in [folder] taken away, with the counts of the
     * languages' words made of them: once, while their family is there — dropped last.
     */
    private fun workTopsTaken(typeId: String, folder: Path) {
        RocksDB.loadLibrary()
        val path = folder.toString()
        val names = Options().use { RocksDB.listColumnFamilies(it, path) }
        if (names.none { String(it) == WORK_FAMILY }) return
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
                    handles.firstOrNull { String(it.name) == LANGUAGE_FAMILY }?.let { countsDeleted(rocks, it) }
                    rocks.dropColumnFamily(handles.first { String(it.name) == WORK_FAMILY })
                }
            }
        } finally {
            handles.forEach(ColumnFamilyHandle::close)
            options.forEach(ColumnFamilyOptions::close)
            adding.close()
        }
        log.info("{}: the tops of the normalized works and the counts of the languages' words taken away", typeId)
    }

    private companion object {
        /** The family the tops of the normalized works were kept in, and the one of the languages' counts. */
        const val WORK_FAMILY = "works"
        const val LANGUAGE_FAMILY = "languages"

        /**
         * The keys of a language: its name — its top made of its counts, kept —, then a nought, then a word's hash —
         * its count; a byte above the nought sorts after them.
         */
        const val SEPARATOR: Byte = 0
        const val PAST: Byte = 1

        /** Every count of every language of the [family] deleted, the languages' own tops kept. */
        fun countsDeleted(db: RocksDB, family: ColumnFamilyHandle) {
            db.newIterator(family).use { cursor ->
                cursor.seekToFirst()
                while (cursor.isValid) {
                    val key = cursor.key()
                    val at = key.indexOf(SEPARATOR)
                    val language = if (at >= 0) key.copyOf(at) else key
                    db.deleteRange(family, language + SEPARATOR, language + PAST)
                    cursor.seek(language + PAST)
                }
            }
        }
    }
}
