package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.matrix.CardMemory
import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.matrix.CudaKernels
import io.github.vlsergey.recommend4me.matrix.NoCardRoom
import io.github.vlsergey.recommend4me.matrix.OnCard
import io.github.vlsergey.recommend4me.matrix.Rows
import kotlin.concurrent.withLock

/**
 * THE SEARCH ON THE CARD ([ProcessorSearch]'s, made there): every site's works put on the card once — their titles' and
 * descriptions' vectors, their values and authors, their sizes — and of every two sites, and of every site with itself,
 * a block of rows of one against the whole other at a time ([Facing]): the cosines of their titles, authors' names and
 * descriptions by products of cuBLAS in half precision, and every model's score of every pair in a kernel of its own
 * (`search.cu`) — the facets the pair shares and whether it is of one author worked out there, of the two works' lists
 * — which keeps of every row the likeliest work of every model with its score; of every work the likeliest of every
 * site kept ([Likeliest]). Nothing of a pair comes back but the works kept and their scores.
 */
@OnCard
internal object CardSearch {
    private val NAMES = listOf("facets_onto", "best") + RowsOnCard.NAMES

    private var compiledFor: Cublas? = null
    private var compiled: CudaKernels? = null

    @Synchronized
    private fun kernels(card: Cublas): CudaKernels? {
        if (compiledFor !== card) {
            compiledFor = card
            compiled = card.kernels(RowsOnCard.source("search.cu"), NAMES)
        }
        return compiled
    }

    /** The pairs of the [search] by the [models] on the [card]: every site cut into runs of [slice] works at most. */
    fun search(
        search: PairSearch,
        models: List<Logistic.Laid>,
        card: Cublas,
        slice: Int = Tiles.SLICE,
        compared: Compared = Compared(search) {},
    ): List<FoundPair> =
        card.lock.withLock {
            val kernels = kernels(card) ?: error("the kernels of the search were not made")
            val likeliest = Likeliest(search, models.size)
            val slices = search.sites.map { Tiles.slices(it, slice) }
            // Every run's works by what they have, made once: a run is faced by every run of every site
            val inverted = slices.map { runs -> runs.map { Inverted(it.works, search.familyOf.size) } }
            // Of every site, the values many of its works have: looked up of every pair, the rest through their works
            val frequent = search.sites.map { Frequent.of(it, search) }
            for (a in search.sites.indices) for (b in search.sites.indices) {
                if (!search.compared(a, b)) continue
                // The weights of the models as the two sites are scored: their sites' weight in the constant
                val between =
                    models
                        .map { it.between(search.sites[a].source, search.sites[b].source) }
                        .flatMap { it.flat().asList() }
                        .toFloatArray()
                Frequent.tell(search, a, b, frequent[a])
                // Of every run of the first site on the card, every run of the second put there in its turn
                for ((r, rows) in slices[a].withIndex()) CardRoom.of(card, 0).use { ofRows ->
                    val x = SiteOnCard(rows.works, inverted[a][r], frequent[a], ofRows, kernels)
                    for ((c, columns) in slices[b].withIndex()) {
                        val tile = Tile(search, a, b, rows, columns)
                        val y = inverted[b][c]
                        // The block as large as the card has room for: halved till it has
                        var planes = Facing.MOST_ROOM
                        while (true) {
                            try {
                                CardRoom.of(card, Facing.LEAST_ROOM).use { own ->
                                    val weights = own.floatsOf(between)
                                    Facing(
                                            tile,
                                            x,
                                            SiteOnCard(columns.works, y, frequent[a], own, kernels),
                                            models.size,
                                            weights,
                                            own,
                                            planes,
                                        )
                                        .offer(kernels, card, likeliest, compared)
                                }
                                break
                            } catch (e: NoCardRoom) {
                                if (planes <= Facing.LEAST_ROOM) throw e
                                planes /= 2
                            }
                        }
                    }
                }
            }
            likeliest.found()
        }
}

/**
 * What a search puts on the card, in a block of the card's memory ([CardMemory], owner, 2026-11-20: every operation
 * with the card's memory inside a block of a least and a most, freed at its exit): freed with the search, or with a
 * pair of sites. Of no room — the card's own memory, not the main memory Windows would lend it — [NoCardRoom]: the
 * search fits itself to the card, a block made of the room it has ([left]), the graph given up for the tiles.
 */
@OnCard
internal class CardRoom private constructor(private val card: Cublas, private val memory: CardMemory) : AutoCloseable {
    /** The bytes of the block not taken yet. */
    val left: Long
        get() = memory.left

    fun floats(count: Long): Cublas.DeviceFloats = memory.floats(count)

    fun bytes(count: Long): Cublas.DeviceBytes = memory.bytes(count)

    fun ints(a: IntArray): Cublas.DeviceBytes = bytes(a.size.toLong() * Int.SIZE_BYTES).also { it.upload(a) }

    fun floatsOf(a: FloatArray): Cublas.DeviceBytes = bytes(a.size.toLong() * Float.SIZE_BYTES).also { it.upload(a) }

    fun longs(a: LongArray): Cublas.DeviceBytes = bytes(a.size.toLong() * Long.SIZE_BYTES).also { it.upload(a) }

    /** The [rows] as whole halves, a row after a row ([RowsOnCard]), by the [kernels] of the search. */
    fun halves(rows: Rows, kernels: CudaKernels): Cublas.DeviceBytes =
        bytes(rows.rows.toLong() * rows.cols * HALF_BYTES).also { RowsOnCard.write(card, kernels, rows, it, 0) }

    /** Page-locked main memory of [bytes]: what is brought back from the card is copied into it. */
    fun pinned(bytes: Long): Cublas.Pinned = memory.pinned(bytes)

    /** Marks a byte each, as a kernel reads them: [Int.SIZE_BYTES] to an int, little-endian. */
    fun marks(marks: BooleanArray): Cublas.DeviceBytes {
        val ints = IntArray((marks.size + Int.SIZE_BYTES - 1) / Int.SIZE_BYTES)
        marks.forEachIndexed { i, m ->
            if (m)
                ints[i / Int.SIZE_BYTES] = ints[i / Int.SIZE_BYTES] or (1 shl (Byte.SIZE_BITS * (i % Int.SIZE_BYTES)))
        }
        return ints(ints)
    }

    override fun close() = memory.close()

    companion object {
        /** A block of the [card]'s memory of [least] bytes at least, of [most] at most ([Cublas.memory]). */
        fun of(card: Cublas, least: Long, most: Long = Long.MAX_VALUE) = CardRoom(card, card.memory(least, most))
    }
}

/**
 * A site on the card: its vectors, whether it has a description, its facets and sizes ([SiteWorks.sizes] one row after
 * another); of every work its values with their weights — those [frequent] of the site whose works face it apart from
 * the rare — and its authors by their places among the site's ([Inverted.authors]), a list a work one after another;
 * and its works by every value ([Inverted]).
 */
@OnCard
internal class SiteOnCard(
    site: SiteWorks,
    val inverted: Inverted,
    val frequent: FrequentValues,
    room: CardRoom,
    kernels: CudaKernels,
) {
    // Whole halves, however the site's works hold them ([RowsOnCard]): half the room of single precision's (a million
    // works of 1024 numbers 6 GB of the card's 16, not 12)
    val titles = room.halves(site.titles, kernels)
    val authorNames = room.halves(site.authorNames, kernels)
    val titleLengths = room.floatsOf(site.titleLengths)
    val authorLengths = room.floatsOf(site.authorLengths)
    val descriptions = room.halves(site.descriptions, kernels)
    val described = room.marks(site.described)

    // The other way: the vectors of the titles; the trigrams of the other texts, one after another ([LetteredText])
    val titleVectors = room.halves(site.titleVectors, kernels)
    val titled = room.marks(site.titled)

    // The shifts of the words' shares from the language's, and the number of the language they are against
    val manners = room.halves(site.manners, kernels)
    val mannerLanguages = room.ints(site.mannerLanguages)
    val letters = site.letters.map { room.halves(it, kernels) }
    val letterLengths =
        room.floatsOf(FloatArray(LETTERED * site.count) { site.letterLengths[it / site.count][it % site.count] })
    val facets = room.longs(site.facets)
    val sizes =
        room.floatsOf(
            FloatArray(site.sizes.size * site.count) { site.sizes[it / site.count][it % site.count].toFloat() }
        )
    /** The frequent values of every work, and the rare. */
    private val frequentValues = Valued.of(site, { frequent.index[it] >= 0 }) { frequent.index[it] }
    val rare = Valued.of(site, { frequent.index[it] < 0 }) { it }
    val frequentAt = room.ints(frequentValues.lists.at)
    val frequentIds = room.ints(frequentValues.lists.entries)
    val frequentWeights = room.floatsOf(frequentValues.weights)

    val rareAt = room.ints(rare.lists.at)
    val rareIds = room.ints(rare.lists.entries)
    val rareWeights = room.floatsOf(rare.weights)
    val at = room.ints(inverted.at)
    val items = room.ints(inverted.items)
    val weights = room.floatsOf(inverted.weights)
    private val authorLists =
        Lists.of(site.authors.map { own -> own.distinct().map { inverted.authors.getValue(it) }.toIntArray() })
    val authorAt = room.ints(authorLists.at)
    val authorPlaces = room.ints(authorLists.entries)
}

/** The bytes of a number of half precision. */
internal const val HALF_BYTES = 2L

/**
 * Of every work, the values [kept] of its own with their weights, a list a work one after another; each written as
 * [written] — a frequent one by its number among the frequent.
 */
@OnCard
internal class Valued(val lists: Lists, val weights: FloatArray) {
    companion object {
        fun of(site: SiteWorks, kept: (Int) -> Boolean, written: (Int) -> Int): Valued {
            val places = site.values.map { own -> own.indices.filter { kept(own[it]) } }
            val lists =
                Lists.of(
                    site.values.indices.map { i -> IntArray(places[i].size) { written(site.values[i][places[i][it]]) } }
                )
            val weights = FloatArray(lists.entries.size)
            site.values.indices.forEach { i ->
                places[i].forEachIndexed { k, p -> weights[lists.at[i] + k] = site.weights[i][p] }
            }
            return Valued(lists, weights)
        }
    }
}

/**
 * Lists of every row one after another ([at] where a row's begin among [entries]) — and of every entry, where the list
 * of the other site's works it stands for begins among the row's ([cum]), how long they are together ([total]): a
 * kernel's thread an entry of those lists, whatever the lists' lengths.
 */
@OnCard
internal class RowLists(
    private val at: IntArray,
    private val entries: IntArray,
    val cum: IntArray,
    val total: IntArray,
) {
    companion object {
        /** The [rows]' lists, of every entry's list as long as [length] says. */
        fun of(rows: Lists, length: (Int) -> Int): RowLists {
            val count = rows.at.size - 1
            val cum = IntArray(rows.entries.size)
            val total = IntArray(count)
            for (i in 0 until count) {
                var sum = 0
                for (k in rows.at[i] until rows.at[i + 1]) {
                    cum[k] = sum
                    sum += length(rows.entries[k])
                }
                total[i] = sum
            }
            return RowLists(rows.at, rows.entries, cum, total)
        }
    }
}
