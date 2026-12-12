package db.source

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.review.ReviewStore
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.withLock
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.rocksdb.ColumnFamilyDescriptor
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.ColumnFamilyOptions
import org.rocksdb.DBOptions
import org.rocksdb.Options
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V60__reviews_into_parts::class.java)

/**
 * THE STORE OF THE REVIEWS MOVED INTO THE STORE OF THE PARTS (owner, 2026-12-05: "put it into the same base where the
 * texts and the texts' vectors are"): V58 wrote the reviews and their vectors to a RocksDB of their own, the source's
 * folder `reviews/`, three families — the reviews, their vectors, their counts (the default one) —; every key of them
 * is written as it is to its family of the parts' store ([ReviewStore]), the counts set to what they were, then the old
 * folder deleted. A file whose reviews V58 moved after this version came writes them where they are kept now, and has
 * no such folder: nothing to do.
 *
 * Read by the store's own reading, its files left as they are; done again from its start if broken off before the
 * folder is gone, it writes the same keys again and sets the counts to the same. A portion at a time, how far told in
 * the log. A migration of the application's own code, given the store it writes to and the source's folder
 * ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V60__reviews_into_parts(private val stored: Lazy<ReviewStore>, private val folder: Path) : BaseJavaMigration() {
    /** The store, opened as the migration runs: a file of no reviews to move opens it not at its start. */
    private val store
        get() = stored.value

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val old = folder.resolve(FOLDER)
        if (!Files.exists(old.resolve(CURRENT))) return
        val names = Options().use { o -> RocksDB.listColumnFamilies(o, old.toString()) }
        val handles = ArrayList<ColumnFamilyHandle>()
        ColumnFamilyOptions().use { family ->
            DBOptions().use { options ->
                RocksDB.openReadOnly(
                        options,
                        old.toString(),
                        names.map { ColumnFamilyDescriptor(it, family) },
                        handles,
                    )
                    .use { db ->
                        val byName = names.map { String(it, Charsets.UTF_8) }.zip(handles).toMap()
                        byName[REVIEW]?.let { copy(db, it, store.reviews, "the reviews moved into the parts' store") }
                        byName[VECTOR]?.let {
                            copy(db, it, store.vectors, "the vectors of the reviews moved into the parts' store")
                        }
                        counts(db, byName.getValue(String(RocksDB.DEFAULT_COLUMN_FAMILY, Charsets.UTF_8)))
                        handles.forEach(ColumnFamilyHandle::close)
                    }
            }
        }
        store.db.flushWal(true)
        old.toFile().deleteRecursively()
        log.info("{} deleted: its reviews kept in the store of the parts", old)
    }

    /** Every key of the [from] family of the old store written as it is to the [to] family of the parts' store. */
    private fun copy(db: RocksDB, from: ColumnFamilyHandle, to: ColumnFamilyHandle, what: String) {
        val progress = LoggedProgress(log, what, db.getLongProperty(from, ESTIMATED_KEYS))
        db.newIterator(from).use { cursor ->
            cursor.seekToFirst()
            while (cursor.isValid) {
                var n = 0L
                WriteBatch().use { batch ->
                    while (cursor.isValid && n < PORTION) {
                        batch.put(to, cursor.key(), cursor.value())
                        cursor.next()
                        n++
                    }
                    store.write(batch)
                }
                progress.advance(n)
            }
        }
        progress.ended()
    }

    /** The counts of the parts' store set to those of the old one, as the writes of the store set them. */
    private fun counts(db: RocksDB, from: ColumnFamilyHandle) =
        store.writing.withLock {
            WriteBatch().use { batch ->
                db.newIterator(from).use { cursor ->
                    cursor.seekToFirst()
                    while (cursor.isValid) {
                        val name = String(cursor.key(), Charsets.UTF_8)
                        store.addTo(batch, name, ByteBuffer.wrap(cursor.value()).getLong() - store.count(name))
                        cursor.next()
                    }
                }
                store.write(batch)
            }
        }

    private companion object {
        /** The old store's folder in the source's own, and its families of the reviews and of their vectors. */
        const val FOLDER = "reviews"
        const val REVIEW = "review"
        const val VECTOR = "vector"

        /** The file of a RocksDB store naming its manifest: a store made has it. */
        const val CURRENT = "CURRENT"

        /** RocksDB's estimate of the keys of a family: what the progress is told of. */
        const val ESTIMATED_KEYS = "rocksdb.estimate-num-keys"

        /** The keys written at a time. */
        const val PORTION = 5000L
    }
}
