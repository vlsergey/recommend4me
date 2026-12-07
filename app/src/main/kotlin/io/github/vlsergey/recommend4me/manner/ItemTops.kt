package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkClusters
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.Arrays
import org.rocksdb.ColumnFamilyHandle
import org.rocksdb.RocksDB
import org.rocksdb.WriteBatch
import org.rocksdb.WriteOptions

/**
 * What an item's top was made of: the [language] the item is in — none of one not known yet —, and the [textHash] of
 * the texts it was counted of.
 */
data class TopMade(val language: String?, val textHash: String)

/** An item's top as kept: what it was made of, and the top. */
class KeptTop(val made: TopMade, val top: WordTop)

/**
 * THE TOPS OF THE SITES' ITEMS ([MannerTops]) (owner, 2026-12-07: "the tops are kept of the original work, not of the
 * normalized one": two versions of one work on two sites are two texts; "without the language"): every one by the
 * item's source and its number — `[source] 0 [item]` → the hash of the texts it was counted of, the item's language,
 * and the top —, whatever its language, of one not known yet too; the tops of a set of items read in the order of their
 * keys; the counts of the [languages] changed as a top of a language is. A work's top is its items' first in the order
 * the work is shown by them that has one ([ofWorks]).
 */
class ItemTops
internal constructor(
    private val db: RocksDB,
    private val family: ColumnFamilyHandle,
    private val languages: LanguageTops,
) {

    /** The tops of the [items] that have one, by their keys: read in the order of their keys, a portion at a time. */
    fun of(items: Collection<ItemKey>): Map<ItemKey, KeptTop> {
        val out = HashMap<ItemKey, KeptTop>()
        forEachOf(items) { portion -> out += portion }
        return out
    }

    /**
     * The tops of the [items] that have one, by their keys, handed to [each] a portion at a time as they are read — in
     * the order of their keys —, none kept: of many items, no more in the memory than a portion's.
     */
    fun forEachOf(items: Collection<ItemKey>, each: (Map<ItemKey, KeptTop>) -> Unit) {
        items
            .distinct()
            .map { it to key(it) }
            // In the order RocksDB keeps the keys: their bytes, each unsigned
            .sortedWith { a, b -> Arrays.compareUnsigned(a.second, b.second) }
            .chunked(PORTION)
            .forEach { portion ->
                val values = db.multiGetAsList(portion.map { family }, portion.map { it.second })
                val read = HashMap<ItemKey, KeptTop>()
                portion.forEachIndexed { k, (item, _) -> values[k]?.let { read[item] = unpack(it) } }
                each(read)
            }
    }

    /**
     * Of the works of the [clusters] named by their items [works], the top every one is read by: of its items, the
     * first in the order the work is shown by them ([WorkClusters.fullestFirst]) that has one — the item with it. None
     * of a work none of whose items has one.
     */
    fun ofWorks(clusters: WorkClusters, works: Collection<ItemKey>): Map<ItemKey, Pair<ItemKey, KeptTop>> {
        val tops = of(works.flatMap { clusters.fullestFirst(it) })
        return works
            .mapNotNull { work ->
                clusters.fullestFirst(work).firstOrNull { it in tops }?.let { work to (it to tops.getValue(it)) }
            }
            .toMap()
    }

    /**
     * The top of the [item] kept as made of [made] — none of both: taken away —, the counts of the languages it was and
     * is of changed by it.
     */
    fun write(item: ItemKey, made: TopMade?, top: WordTop?) {
        val before = of(listOf(item))[item]
        WriteBatch().use { batch ->
            if (before != null) {
                batch.delete(family, key(item))
                before.made.language?.let { languages.count(batch, it, before.top, -1) }
            }
            if (made != null && top != null) {
                batch.put(family, key(item), pack(made, top))
                made.language?.let { languages.count(batch, it, top, 1) }
            }
            WriteOptions().use { db.write(it, batch) }
        }
    }

    private companion object {
        /** After the source of an item's key: no character of a source's id. */
        const val SEPARATOR: Byte = 0

        /** The items whose tops are read at once: memory, not meaning. */
        const val PORTION = 1000

        /** The key of the [item]: its source, the separator, its number. */
        fun key(item: ItemKey): ByteArray =
            item.source.toByteArray() + SEPARATOR + ByteBuffer.allocate(Long.SIZE_BYTES).putLong(item.id).array()

        /** A top as kept: the hash of its texts, its language — empty of none —, the top. */
        fun pack(made: TopMade, top: WordTop): ByteArray =
            ByteArrayOutputStream()
                .also { out ->
                    DataOutputStream(out).use {
                        it.writeUTF(made.textHash)
                        it.writeUTF(made.language.orEmpty())
                        it.write(top.pack())
                    }
                }
                .toByteArray()

        fun unpack(bytes: ByteArray): KeptTop {
            val input = ByteArrayInputStream(bytes)
            val data = DataInputStream(input)
            val hash = data.readUTF()
            val language = data.readUTF().takeIf { it.isNotEmpty() }
            return KeptTop(TopMade(language, hash), WordTop.unpack(bytes, bytes.size - input.available()))
        }
    }
}
