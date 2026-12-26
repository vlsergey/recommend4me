package io.github.vlsergey.recommend4me.capture

import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions

/**
 * THE HTML OF THE PAGES A SOURCE KEEPS, OUTSIDE ITS DATABASE (owner, 2026-12-05: "and the HTML pages there too"): a
 * family of the store of the texts of its parts ([io.github.vlsergey.recommend4me.part.PartStore]), a page by its
 * address, as it came — compressed by the store with a dictionary of the pages themselves, the same markup of every
 * page of a site compressed once. [CapturedPageRepository] keeps the work, the date of capture and the date of
 * successful parsing. A missing parse date marks the page for another attempt.
 */
class CapturedHtml internal constructor(private val db: RocksDB, private val family: ColumnFamilyHandle) :
    AutoCloseable {
    private val writeOptions = WriteOptions()

    fun put(url: String, html: String) = db.put(family, key(url), html.toByteArray(Charsets.UTF_8))

    /** The HTML of the page [url]; none of a page not kept. */
    fun of(url: String): String? = db.get(family, key(url))?.toString(Charsets.UTF_8)

    /** Check the stored size without copying the markup to the JVM. */
    fun contains(url: String): Boolean = db.get(family, key(url), ByteArray(0)) > 0

    /** The pages [urls] gone, in one write. */
    fun forget(urls: Collection<String>) {
        if (urls.isEmpty()) return
        WriteBatch().use { batch ->
            urls.forEach { batch.delete(family, key(it)) }
            db.write(writeOptions, batch)
        }
    }

    /** What the view holds of its own: closed by the store it is of, before the store. */
    override fun close() = writeOptions.close()

    private companion object {
        fun key(url: String) = url.toByteArray(Charsets.UTF_8)
    }
}
