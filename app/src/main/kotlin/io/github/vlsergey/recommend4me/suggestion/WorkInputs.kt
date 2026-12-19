package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.setvector.SetKind
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.textvector.TextVectors
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(WorkInputs::class.java)

/**
 * THE INPUTS OF SOME WORKS: the vectors of their texts, pictures and sets as blocks a model reads ([blocks], [read]),
 * given the card put there and freed as they are closed; and whether each work has the vector of one of its texts at
 * least ([encoded]). Read with the rest of what the facets of the works read alike ([WorksRead]), or alone, for a task
 * made once and walked again and again ([FittingPortion]).
 */
internal class WorkInputs(val blocks: List<InputBlock>, val preloaded: PreloadedInputs) : AutoCloseable {
    val encoded = preloaded.encoded

    /** The inputs on the card freed: nothing reads them after. */
    override fun close() {
        blocks.forEach { it.onCard?.close() }
    }

    companion object {
        /** No input of the [count] works: of a reading of their values alone. */
        fun none(count: Int) = WorkInputs(emptyList(), PreloadedInputs(emptyList(), emptyList(), BooleanArray(count)))

        /**
         * The inputs of the works [ids] read of the [store] ([inputs]) — the texts' vectors of the [encoder], the
         * pictures' of the [imageEncoder], the [sets]' — and put on the [card] when given.
         */
        fun read(
            store: SourceStore,
            ids: List<Long>,
            encoder: TextEncoder,
            imageEncoder: String?,
            sets: Map<SetKind, Long>,
            card: Cublas?,
        ): WorkInputs = inputs(store, ids, encoder, imageEncoder, sets, card)
    }
}

/** All rows of one portion read once for a fitting. No database handle, model or card allocation is kept. */
internal class PreloadedInputs(
    private val texts: List<PackedBlock>,
    private val others: List<InputBlock>,
    val encoded: BooleanArray,
) {
    /** Prepare both processor and card rows before handing a portion to the model. */
    fun prepare(card: Cublas?): WorkInputs {
        val blocks = ArrayList<InputBlock>(texts.size + others.size)
        var ready = false
        try {
            texts.forEach { blocks += it.block(card) }
            others.forEach { b ->
                val gpu = card?.let { blockOnCard(it, b.name, b.vectors, b.rows) }
                blocks += if (gpu == null) b else InputBlock(b.name, b.vectors, b.rows, gpu)
            }
            return WorkInputs(blocks, this).also { ready = true }
        } finally {
            if (!ready) blocks.forEach { it.onCard?.close() }
        }
    }
}

/**
 * Every input of the [ids], as the model of the grades reads them: a block of every text that has vectors (the title,
 * the description, the notes, the site's lines), of every picture block, of every set (the reviews, the screenshots),
 * read by their keys.
 *
 * A BLOCK OF THE WORKS THAT HAVE IT ALONE ([InputBlock]): texts stay packed until they reach the [card]
 * ([PackedTexts]), pictures and sets are laid out in half precision ([Gathered]).
 */
private fun inputs(
    store: SourceStore,
    ids: List<Long>,
    encoder: TextEncoder,
    imageEncoder: String?,
    sets: Map<SetKind, Long>,
    card: Cublas?,
): WorkInputs {
    val texts = TextVectors.blocks(store.id, store.schema).mapValues { it.value.first }
    // Where the time goes, of a pass over every work: every kind of vector read, the blocks laid out, put on the card
    val gathered = InputsGathered(ids)
    readOf(store, ids, encoder, texts, imageEncoder, sets, gathered)
    val packed = gathered.texts.map { (name, g) -> g.prepared(name) }
    val encoded = BooleanArray(ids.size)
    packed.forEach { block -> block.rows.forEach { encoded[it] = true } }
    val others =
        gathered.blocks.map { (name, g) ->
            val (vectors, rows) = g.laidOut()
            InputBlock(name, vectors, rows)
        }
    gathered.mark()
    val out = PreloadedInputs(packed, others, encoded).prepare(card)
    logInputs(store, ids, out.blocks, gathered, card != null)
    return out
}

/**
 * The vectors of the works [ids] gathered into the rows of their blocks as they are read ([Gathered]), and where the
 * time goes: how many were read when each kind of them was done ([mark]).
 */
private class InputsGathered(private val ids: List<Long>) {
    private val row = ids.withIndex().associate { (i, id) -> id to i }
    val texts = LinkedHashMap<String, PackedTexts>()
    val blocks = LinkedHashMap<String, Gathered>()
    private var read = 0

    /** How many vectors were read, and the time in nanoseconds, at the start and at every [mark]. */
    val marks = arrayListOf(0 to System.nanoTime())

    /** A vector of the work [id] read, of the [block]. */
    fun put(id: Long, block: String, v: FloatArray) {
        read++
        val i = row[id] ?: return
        blocks.getOrPut(block) { Gathered(ids.size, v.size) }.put(i, v)
    }

    /** A text's scale and signed bytes, in the order the database reader gave them. */
    fun text(id: Long, block: String, bytes: ByteArray) {
        read++
        val i = row[id] ?: return
        texts.getOrPut(block) { PackedTexts(ids.size, bytes.size - Short.SIZE_BYTES) }.put(i, bytes)
    }

    /** A picture's vector already in half precision. */
    fun halves(id: Long, block: String, bytes: ByteArray) {
        read++
        val i = row[id] ?: return
        blocks.getOrPut(block) { Gathered(ids.size, bytes.size / HALF_BYTES) }.putHalves(i, bytes)
    }

    /** A kind of vector read, or a stage done: how many were read by now, and when. */
    fun mark() {
        marks += read to System.nanoTime()
    }
}

/**
 * The vectors of the works [ids] alone read by their keys, a kind after another: the texts', the pictures' by the
 * [imageEncoder], the sets'.
 */
private fun readOf(
    store: SourceStore,
    ids: List<Long>,
    encoder: TextEncoder,
    texts: Map<String, String>,
    imageEncoder: String?,
    sets: Map<SetKind, Long>,
    gathered: InputsGathered,
) {
    store.textVectors.forEachPacked(ids, encoder.id, texts.keys) { id, key, bytes ->
        gathered.text(id, texts.getValue(key), bytes)
    }
    gathered.mark()
    imageEncoder?.let { e ->
        store.pictures.itemVectors.itemHalvesOf(ids, e).forEach { (id, own) ->
            own.forEach { (block, v) -> gathered.halves(id, block, v) }
        }
    }
    gathered.mark()
    store.setVectors.ofMany(ids, sets).forEach { (id, own) -> own.forEach { (block, v) -> gathered.put(id, block, v) } }
    gathered.mark()
}

/**
 * The time of reading the inputs of a pass in the log: of every kind of vector, how many were read and in how long; the
 * blocks laid out; put on the card, when [onCard]. Of a portion of a pass it is told ([LOGGED_INPUTS] works at least),
 * of a page it is a detail of the log.
 */
private fun logInputs(
    store: SourceStore,
    ids: List<Long>,
    out: List<InputBlock>,
    gathered: InputsGathered,
    onCard: Boolean,
) {
    val marks = gathered.marks
    fun count(k: Int) = marks[k].first - marks[k - 1].first
    fun millis(k: Int) = (marks[k].second - marks[k - 1].second) / NANOS_IN_MILLI
    val laidOut = marks.last().second
    val message =
        "{}: the inputs of {} works, {} MB: the texts' {} vectors read in {} ms, the pictures' {} in {} ms, " +
            "the sets' {} in {} ms; the {} blocks laid out in {} ms{}"
    val told =
        arrayOf<Any?>(
            store.id,
            ids.size,
            out.sumOf { it.rows.size.toLong() * it.dim * HALF_BYTES } / BYTES_IN_MB,
            count(TEXTS),
            millis(TEXTS),
            count(PICTURES),
            millis(PICTURES),
            count(SETS),
            millis(SETS),
            out.size,
            millis(LAID_OUT),
            if (onCard) ", put on the card in ${(System.nanoTime() - laidOut) / NANOS_IN_MILLI} ms" else "",
        )
    if (ids.size >= LOGGED_INPUTS) log.info(message, *told) else log.debug(message, *told)
}

/**
 * The works of a reading from which the time of reading its inputs is told in the log: of a portion of a pass, not of a
 * page.
 */
private const val LOGGED_INPUTS = 1000

/** The bytes of a number in half precision, as the vectors are kept. */
private const val HALF_BYTES = 2

/** Bytes in a megabyte: the size of the inputs, as the log tells it. */
private const val BYTES_IN_MB = 1 shl 20

/** Nanoseconds in a millisecond: the times of the log are told in milliseconds. */
private const val NANOS_IN_MILLI = 1_000_000

/** The mark of the reading ([InputsGathered.marks]) after the texts. */
private const val TEXTS = 1

/** The mark of the reading after the pictures. */
private const val PICTURES = 2

/** The mark of the reading after the sets. */
private const val SETS = 3

/** The mark of the reading after the blocks were laid out. */
private const val LAID_OUT = 4
