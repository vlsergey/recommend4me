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

/** An item's top as kept: the [language] the item is in — none of one not known yet —, and the top. */
class KeptTop(val language: String?, val top: WordTop)

/** The three consumers read different parts of the same stored record. */
internal class ItemTopChanges {
    /** Predictions use both the top and the language used to select the model's reference top. */
    val items = HashSet<ItemKey>()

    /** Authors and series sum only the word and character counts. */
    val statistics = HashSet<ItemKey>()

    /** At least one language gained or lost word counts. */
    var languageCounts = false
}

/** Which aggregates a single write changed, independently of the work's own language marker. */
internal class TopChange(val statistics: Boolean, val languageCounts: Boolean)

/**
 * THE TOPS OF THE SITES' ITEMS ([MannerTops]) (owner, 2026-12-07: "the tops are kept of the original work, not of the
 * normalized one": two versions of one work on two sites are two texts; "without the language"): every one by the
 * item's source and its number — `[source] 0 [item]` → the item's language and the top —, whatever its language, of one
 * not known yet too; the tops of a set of items read in the order of their keys; the counts of the [languages] changed
 * as a top of a language is. A work's top is its items' first in the order the work is shown by them that has one
 * ([ofWorks]).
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
    fun forEachOf(
        items: Collection<ItemKey>,
        include: (ItemKey, String?) -> Boolean = { _, _ -> true },
        each: (Map<ItemKey, KeptTop>) -> Unit,
    ) {
        items
            .distinct()
            .map { it to key(it) }
            // In the order RocksDB keeps the keys: their bytes, each unsigned
            .sortedWith { a, b -> Arrays.compareUnsigned(a.second, b.second) }
            .chunked(PORTION)
            .forEach { portion ->
                val values = db.multiGetAsList(portion.map { family }, portion.map { it.second })
                val read = HashMap<ItemKey, KeptTop>()
                portion.forEachIndexed { k, (item, _) ->
                    val bytes = values[k] ?: return@forEachIndexed
                    unpack(bytes) { include(item, it) }?.let { read[item] = it }
                }
                each(read)
            }
    }

    /**
     * A dated language change can have been undone before the queue catches up. Check the stored language before
     * decoding the word arrays. Only a chapter edit ([counted], null for a text now gone) requires comparing totals.
     */
    internal fun update(
        items: Collection<ItemKey>,
        counted: Map<ItemKey, WordTop?>,
        languageOf: Map<ItemKey, String>,
    ): ItemTopChanges {
        val previous = HashMap<ItemKey, KeptTop>()
        forEachOf(items, { key, language -> key in counted || language != languageOf[key] }) { previous += it }
        val changed = ItemTopChanges()
        for (item in previous.keys + counted.keys) {
            val before = previous[item]
            val top = if (item in counted) counted[item] else before?.top
            val change = write(item, before, top?.let { KeptTop(languageOf[item], it) }) ?: continue
            changed.items += item
            if (change.statistics) changed.statistics += item
            if (change.languageCounts) changed.languageCounts = true
        }
        return changed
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
     * The top of the [item] kept as [kept] — none: taken away —, it [before], the counts of the languages it was and is
     * of changed by it.
     */
    internal fun write(item: ItemKey, before: KeptTop?, kept: KeptTop?): TopChange? {
        val languageChanged = before?.language != kept?.language
        val wordsChanged = !sameWords(before?.top, kept?.top)
        val statisticsChanged = wordsChanged || !sameText(before?.top, kept?.top)
        if (!statisticsChanged && !languageChanged) return null
        val moveCounts = languageChanged || (wordsChanged && kept?.language != null)
        WriteBatch().use { batch ->
            if (kept == null) batch.delete(family, key(item)) else batch.put(family, key(item), pack(kept))
            if (moveCounts) {
                before?.language?.let { languages.count(batch, it, before.top, -1) }
                kept?.language?.let { languages.count(batch, it, kept.top, 1) }
            }
            WriteOptions().use { db.write(it, batch) }
        }
        return TopChange(statisticsChanged, moveCounts)
    }

    private companion object {
        fun sameWords(a: WordTop?, b: WordTop?): Boolean =
            a === b ||
                (a != null &&
                    b != null &&
                    a.total == b.total &&
                    a.hashes.contentEquals(b.hashes) &&
                    a.counts.contentEquals(b.counts))

        fun sameText(a: WordTop?, b: WordTop?): Boolean =
            a?.text === b?.text || a?.text?.pack().contentEquals(b?.text?.pack())

        /** After the source of an item's key: no character of a source's id. */
        const val SEPARATOR: Byte = 0

        /** The items whose tops are read at once: memory, not meaning. */
        const val PORTION = 1000

        /** The key of the [item]: its source, the separator, its number. */
        fun key(item: ItemKey): ByteArray =
            item.source.toByteArray() + SEPARATOR + ByteBuffer.allocate(Long.SIZE_BYTES).putLong(item.id).array()

        /**
         * A top as kept: a word left empty — where the tops written before 2026-12-09 kept a hash of the texts they
         * were counted of, read by nothing since (owner: whether anything is made anew is told by dates) —, its
         * language — empty of none —, the top.
         */
        fun pack(kept: KeptTop): ByteArray =
            ByteArrayOutputStream()
                .also { out ->
                    DataOutputStream(out).use {
                        it.writeUTF("")
                        it.writeUTF(kept.language.orEmpty())
                        it.write(kept.top.pack())
                    }
                }
                .toByteArray()

        inline fun unpack(bytes: ByteArray, include: (String?) -> Boolean): KeptTop? {
            val input = ByteArrayInputStream(bytes)
            val data = DataInputStream(input)
            data.readUTF()
            val language = data.readUTF().takeIf { it.isNotEmpty() }
            if (!include(language)) return null
            return KeptTop(language, WordTop.unpack(bytes, bytes.size - input.available()))
        }
    }
}
