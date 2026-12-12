package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.capture.CapturedHtml
import io.github.vlsergey.recommend4me.review.ReviewStore
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.vector.Vectors
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.CompressionOptions
import org.rocksdb.CompressionType
import org.rocksdb.DBOptions
import org.rocksdb.Options
import org.rocksdb.RocksDB

/**
 * THE TEXTS OF THE PARTS OF ONE SOURCE'S WORKS AND THEIR VECTORS, ITS REVIEWS AND PAGES, KEPT OUTSIDE THE DATABASE
 * (user, 2026-11-17): a million works of a dump are tens of gigabytes of text and hundreds of their vectors, which a
 * database file of H2 would hold badly — slow to compact and to copy, all of it lost with a file broken. Kept by
 * RocksDB — a library's store of keys and values, no format of our own — in the source's folder ([FOLDER]), every part
 * by its item and its id:
 * - its text in [TEXT], compressed by zstd with a dictionary trained on the texts themselves, the same words of every
 *   chapter compressed once;
 * - the vectors of its windows in [WINDOWS], half precision, as they are: numbers do not compress. Kept apart from
 *   their keys, in files shared by thousands of parts;
 * - the codes of the vectors of its pieces in [PIECES], 32 bytes a piece — and of the texts of the item's fields by the
 *   key `text:<field>` in the place of a part's id;
 * - the full-text vectors of its windows in [FULL_TEXT] ([io.github.vlsergey.recommend4me.fulltext.FullTextVectors]),
 *   of its text fields' too: what a search reads whole, in the order of the keys — in files of their own, not apart
 *   from their keys, the store's files of tens of megabytes read one after another;
 * - the reviews of the source's works, their vectors and their counts ([reviews], [REVIEW], [REVIEW_VECTOR],
 *   [REVIEW_COUNT]): beside the texts and their vectors, a write to several of them one batch of the one log;
 * - the HTML of the pages the source keeps, by their addresses ([pages], [PAGE]), compressed as the texts are.
 *
 * What a part has — whether its text is kept, its windows encoded and by what — the database says ([PartRepository]);
 * this holds the bytes. A value written goes to the store's log first: a stop between keeps it, or loses it whole. A
 * column family an older version kept and this one keeps no more ([FORMER]) is dropped as the store opens, with
 * everything in it — RocksDB opens a store with every family it has, or not at all. Opened at once, or — [whenAsked],
 * the tests' sites, most of which a scenario never reads — as it is first used.
 */
class PartStore(private val folder: Path, whenAsked: Boolean) : AutoCloseable {
    private val handles = ArrayList<ColumnFamilyHandle>()
    private val options = DBOptions().setCreateIfMissing(true).setCreateMissingColumnFamilies(true)
    private val textOptions =
        ColumnFamilyOptions()
            .setCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setCompressionOptions(
                CompressionOptions().setMaxDictBytes(DICTIONARY_BYTES).setZStdMaxTrainBytes(DICTIONARY_TRAINING_BYTES)
            )
            .setBottommostCompressionType(CompressionType.ZSTD_COMPRESSION)
            .setBottommostCompressionOptions(
                CompressionOptions()
                    .setEnabled(true)
                    .setMaxDictBytes(DICTIONARY_BYTES)
                    .setZStdMaxTrainBytes(DICTIONARY_TRAINING_BYTES)
            )
    // The vectors, written once and never changed, kept apart from their keys (RocksDB's integrated BlobDB): a part's
    // tens of kilobytes written once into files shared by thousands of parts, and the compaction moving the keys and
    // their references alone — not every part's vectors again at every level, 90-380 MB a compaction of ficbook's store
    // on the disk of the data (owner, 2026-11-25: "but not a file a chapter")
    private val vectorOptions =
        ColumnFamilyOptions()
            .setCompressionType(CompressionType.NO_COMPRESSION)
            .setEnableBlobFiles(true)
            .setMinBlobSize(BLOB_LEAST)
            .setBlobFileSize(BLOB_FILE)
            .setBlobCompressionType(CompressionType.NO_COMPRESSION)
            .setEnableBlobGarbageCollection(true)
    // The full-text vectors: read whole by every search, a part's few kilobytes beside its key, numbers that do not
    // compress
    private val fullTextOptions = ColumnFamilyOptions().setCompressionType(CompressionType.NO_COMPRESSION)
    private val opened = lazy { open() }
    private val db: RocksDB
        get() = opened.value

    init {
        if (!whenAsked) opened.value
    }

    /** The store opened, [handles] its families'. */
    private fun open(): RocksDB {
        RocksDB.loadLibrary()
        val path = Files.createDirectories(folder.resolve(FOLDER))
        val kept =
            listOf(
                ColumnFamilyDescriptor(RocksDB.DEFAULT_COLUMN_FAMILY, vectorOptions),
                ColumnFamilyDescriptor(TEXT.toByteArray(), textOptions),
                ColumnFamilyDescriptor(WINDOWS.toByteArray(), vectorOptions),
                ColumnFamilyDescriptor(PIECES.toByteArray(), vectorOptions),
                ColumnFamilyDescriptor(FULL_TEXT.toByteArray(), fullTextOptions),
                // The reviews compressed as the texts are, by a dictionary of their own, trained on the family's files
                ColumnFamilyDescriptor(REVIEW.toByteArray(), textOptions),
                // A review's vector, a kilobyte at most, beside its key, read item after item
                ColumnFamilyDescriptor(REVIEW_VECTOR.toByteArray(), fullTextOptions),
                ColumnFamilyDescriptor(REVIEW_COUNT.toByteArray(), fullTextOptions),
                // A site's pages share most of their markup: a dictionary of their own compresses it once
                ColumnFamilyDescriptor(PAGE.toByteArray(), textOptions),
            )
        // A store not made yet has no families to list
        val present =
            if (!Files.exists(path.resolve(CURRENT))) emptyList()
            else
                Options().use { o -> RocksDB.listColumnFamilies(o, path.toString()).map { String(it, Charsets.UTF_8) } }
        val former = FORMER.filter { it in present }
        val db =
            RocksDB.open(
                options,
                path.toString(),
                kept + former.map { ColumnFamilyDescriptor(it.toByteArray()) },
                handles,
            )
        // What an older version kept, dropped: its files deleted by the store
        handles.drop(kept.size).toList().forEach { handle ->
            db.dropColumnFamily(handle)
            handles.remove(handle)
            handle.close()
        }
        return db
    }

    /** The [index]th of the families, the store opened. */
    private fun family(index: Int): ColumnFamilyHandle = db.let { handles[index] }

    private val texts
        get() = family(1)

    private val windows
        get() = family(2)

    private val piecesFamily
        get() = family(PIECES_INDEX)

    /**
     * The codes of the pieces of every text of an item — a part's id, or a text field's ([PieceRepository]) — one after
     * another ([io.github.vlsergey.recommend4me.piece.PieceCodebook]).
     */
    val pieces by lazy { PartValues(db, piecesFamily) }

    private val fullTextFamily
        get() = family(FULL_TEXT_INDEX)

    /**
     * The full-text vectors of the windows of every text of an item, by its id as [pieces]
     * ([FullTextVectorRepository]).
     */
    val fullText by lazy { PartValues(db, fullTextFamily) }

    /** The reviews of the source's works and their vectors ([ReviewStore]). */
    val reviews by lazy {
        ReviewStore(db, family(REVIEW_INDEX), family(REVIEW_VECTOR_INDEX), family(REVIEW_COUNT_INDEX))
    }

    /** The HTML of the pages the source keeps ([CapturedHtml]). */
    val pages by lazy { CapturedHtml(db, family(PAGE_INDEX)) }

    /** The text of the part [partId] of the item in the [form] asked; none of a part of none. */
    fun text(itemId: String, partId: String, form: TextForm): String? =
        db.get(texts, key(itemId, partId))?.let { form.of(it.toString(Charsets.UTF_8)) }

    /** The texts of the parts [partIds] of the item in the [form] asked, by part; a part of none left out. */
    fun texts(itemId: String, partIds: Collection<String>, form: TextForm): Map<String, String> =
        multiGet(db, texts, itemId, partIds) { form.of(it.toString(Charsets.UTF_8)) }

    /**
     * The texts of the [parts] of many items — item and part — read by one MultiGet in the order of their keys: the
     * store's files read one way along the disk, not a seek back and forth an item. In the [form] asked; a part of none
     * left out.
     */
    fun texts(parts: Collection<Pair<String, String>>, form: TextForm): Map<Pair<String, String>, String> {
        val asked = parts.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        if (asked.isEmpty()) return emptyMap()
        val values = db.multiGetAsList(List(asked.size) { texts }, asked.map { (item, part) -> key(item, part) })
        return asked.indices
            .mapNotNull { i -> values[i]?.let { asked[i] to form.of(it.toString(Charsets.UTF_8)) } }
            .toMap()
    }

    fun putText(itemId: String, partId: String, text: String) =
        db.put(texts, key(itemId, partId), text.toByteArray(Charsets.UTF_8))

    /**
     * The vectors of the windows of the parts [partIds] of the item in their order, by part; a part of none left out.
     */
    fun windows(itemId: String, partIds: Collection<String>): Map<String, List<FloatArray>> =
        multiGet(db, windows, itemId, partIds, ::vectorsOf)

    fun putWindows(itemId: String, partId: String, vectors: List<FloatArray>) =
        db.put(windows, key(itemId, partId), bytesOf(vectors))

    /** Everything of the item gone: its texts and their vectors, as the work is removed. */
    fun forget(itemId: String) {
        val from = (itemId + SEPARATOR).toByteArray(Charsets.UTF_8)
        val to = (itemId + AFTER_SEPARATOR).toByteArray(Charsets.UTF_8)
        listOf(texts, windows, piecesFamily, fullTextFamily).forEach { db.deleteRange(it, from, to) }
    }

    override fun close() {
        if (opened.isInitialized()) {
            reviews.close()
            pages.close()
            handles.forEach(ColumnFamilyHandle::close)
            db.close()
        }
        listOf(options, textOptions, vectorOptions, fullTextOptions).forEach { it.close() }
    }

    internal companion object {
        /** The store's folder in the source's own. */
        const val FOLDER = "parts"

        // The places of the families among those the store is opened with
        private const val PIECES_INDEX = 3
        private const val FULL_TEXT_INDEX = 4
        private const val REVIEW_INDEX = 5
        private const val REVIEW_VECTOR_INDEX = 6
        private const val REVIEW_COUNT_INDEX = 7
        private const val PAGE_INDEX = 8

        const val TEXT = "text"
        const val WINDOWS = "windows"
        const val PIECES = "pieces"
        const val FULL_TEXT = "fullText"
        const val REVIEW = "review"
        const val REVIEW_VECTOR = "reviewVector"
        const val REVIEW_COUNT = "reviewCount"
        const val PAGE = "page"

        /**
         * The column families an older version kept and this one keeps no more: the vectors of the paragraphs, gone
         * (2026-12-02) — the tags by a work's text are held against its windows.
         */
        private val FORMER = listOf("paragraphs")

        /** The file of a RocksDB store naming its manifest: a store made has it. */
        const val CURRENT = "CURRENT"

        /** Between the item and the part in a key: no id has it. */
        const val SEPARATOR = '\u0000'

        /** Past every key of an item: the separator's next. */
        const val AFTER_SEPARATOR = '\u0001'

        /**
         * The least value kept apart from its key — a part's vectors, not a gap's —, and the size of a file of them.
         */
        const val BLOB_LEAST = 4L * 1024
        const val BLOB_FILE = 256L * 1024 * 1024

        /** The dictionary zstd compresses the texts of a file of the store with, trained on a hundred times as much. */
        const val DICTIONARY_BYTES = 64 * 1024
        const val DICTIONARY_TRAINING_BYTES = 100 * DICTIONARY_BYTES

        fun key(itemId: String, partId: String) = (itemId + SEPARATOR + partId).toByteArray(Charsets.UTF_8)

        fun bytesOf(vectors: List<FloatArray>): ByteArray {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { d ->
                d.writeInt(vectors.size)
                vectors.forEach { v ->
                    val half = Vectors.half(v)
                    d.writeInt(half.size)
                    d.write(half)
                }
            }
            return out.toByteArray()
        }

        fun vectorsOf(bytes: ByteArray): List<FloatArray> =
            DataInputStream(ByteArrayInputStream(bytes)).use { d ->
                List(d.readInt()) { Vectors.fromHalf(ByteArray(d.readInt()).also(d::readFully)) }
            }
    }
}

/**
 * One kind of value of the texts of an item kept as bytes, by the item and the text's id: a column family of the store.
 */
class PartValues(private val db: RocksDB, private val family: ColumnFamilyHandle) {
    fun put(itemId: String, partId: String, bytes: ByteArray) = db.put(family, PartStore.key(itemId, partId), bytes)

    fun delete(itemId: String, partId: String) = db.delete(family, PartStore.key(itemId, partId))

    /** The values of the texts [partIds] of the item, by text; a text of none left out. */
    fun of(itemId: String, partIds: Collection<String>): Map<String, ByteArray> =
        multiGet(db, family, itemId, partIds) { it }

    /** Every value kept, in the order of the keys — read as one pass of the store —: its item, its text, its bytes. */
    fun forEach(action: (itemId: String, partId: String, bytes: ByteArray) -> Unit) {
        db.newIterator(family).use { cursor ->
            cursor.seekToFirst()
            while (cursor.isValid) {
                val key = cursor.key().toString(Charsets.UTF_8)
                action(
                    key.substringBefore(PartStore.SEPARATOR),
                    key.substringAfter(PartStore.SEPARATOR),
                    cursor.value(),
                )
                cursor.next()
            }
        }
    }
}

/** The values of the [family] of the texts [partIds] of the item, read together, by text; a text of none left out. */
private fun <T> multiGet(
    db: RocksDB,
    family: ColumnFamilyHandle,
    itemId: String,
    partIds: Collection<String>,
    read: (ByteArray) -> T,
): Map<String, T> {
    if (partIds.isEmpty()) return emptyMap()
    val ids = partIds.distinct()
    val values = db.multiGetAsList(List(ids.size) { family }, ids.map { PartStore.key(itemId, it) })
    return ids.indices.mapNotNull { i -> values[i]?.let { ids[i] to read(it) } }.toMap()
}
