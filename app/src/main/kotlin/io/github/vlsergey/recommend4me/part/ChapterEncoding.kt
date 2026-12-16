package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.FullTextVectors
import io.github.vlsergey.recommend4me.fulltext.TextWindow
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.text.TextForm
import java.time.Instant

/**
 * The encoder of the texts, and the centre of the source's chapters their full-text vectors are made by
 * ([io.github.vlsergey.recommend4me.fulltext.FullTextCentres]).
 */
internal class Encoding(val encoder: TextEncoder, val centre: FullTextCentre) {
    /**
     * What the parts' windows are encoded by, as the index of the list keeps it: a change of it makes every part again.
     * The centre is the source's own, told apart by the source ([PartVectors]).
     */
    val key: String
        get() = encoder.windowsId
}

/** A batch of parts of one source to encode. */
internal class Batch(val source: SourceStore, val parts: List<PartWaiting>)

/**
 * THE PARTS OF THE WORKS ENCODED A BATCH AT A TIME, by [with]: the windows of every part by the encoder and the
 * full-text vectors of the windows — a site's centres of a new version of the application make the full-text vectors
 * anew by its migration, of the windows kept.
 */
internal class ChapterEncoding(private val with: Encoding) {
    private val encoder = with.encoder

    /**
     * Of every step of the encoding, the milliseconds it took over the batches encoded, and the parts and characters.
     */
    private val took = LinkedHashMap<String, Long>()
    private var parts = 0
    private var lost = 0
    private var chars = 0L

    /** The [block] of the step [step], its time added to the step's. */
    private fun <T> timed(step: String, block: () -> T): T {
        val began = System.nanoTime()
        try {
            return block()
        } finally {
            took.merge(step, (System.nanoTime() - began) / NANOS, Long::plus)
        }
    }

    /** What the batches encoded took, of every step, as the log tells it. */
    fun told(): String =
        "$parts parts of $chars characters, $lost of their texts lost: " +
            took.entries.joinToString(", ") { (step, ms) -> "$step $ms" }

    /** The batches of the parts [waiting] of the source [s], [BATCH] parts each. */
    fun batchesOf(s: SourceStore, waiting: List<PartWaiting>): List<Batch> = waiting.chunked(BATCH).map { Batch(s, it) }

    /**
     * The parts of the [batch] encoded and dated encoded as their texts were read — a part whose text the store lost
     * dated too, as of no vectors: nothing of it waits.
     */
    fun encode(batch: Batch) {
        val at = Instant.now()
        val todo = timed("texts read") { batch.source.parts.windows.texts(batch.parts, TextForm.ORIGINAL) }
        lost += batch.parts.size - todo.size
        parts += todo.size
        chars += todo.sumOf { it.content.length.toLong() }
        if (todo.isNotEmpty()) windows(batch, todo)
        timed("dated") {
            batch.source.parts.windows.encoded(batch.parts.map { Triple(it.itemId, it.partId, it.hash) }, at)
        }
    }

    /** The windows of the parts [todo] of the [batch] and their full-text vectors. */
    private fun windows(batch: Batch, todo: List<PartToEncode>) {
        val s = batch.source
        val windows = timed("windows encoded") { encoder.encodeWindows(todo.map { it.content }) }
        todo.forEachIndexed { i, part ->
            timed("windows kept") { s.parts.windows.saveVectors(part.itemId, part.partId, part.hash, windows[i]) }
            timed("full text") { saveFullText(s, part, windows[i]) }
        }
    }

    /**
     * The full-text vectors of the [windows] of the [part], by the centre of the source's chapters, each window with
     * its characters in the part's text; nothing of windows of another text than the part's of now.
     */
    private fun saveFullText(s: SourceStore, part: PartToEncode, windows: List<FloatArray>) {
        val centre = with.centre
        val spans = encoder.windowSpans(part.content)
        if (spans.size != windows.size) return
        val packed = FullTextVectors.pack(spans.zip(windows) { r, v -> TextWindow(r.first, r.last + 1, v) }, centre)
        s.parts.fullText.save(part.itemId, part.partId, centre.key, packed)
    }

    private companion object {
        /** Parts per encoder call: a chapter is tens of windows already. */
        const val BATCH = 8

        private const val NANOS = 1_000_000L
    }
}
