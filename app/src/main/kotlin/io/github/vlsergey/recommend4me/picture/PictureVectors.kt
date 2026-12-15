package io.github.vlsergey.recommend4me.picture

import io.github.vlsergey.recommend4me.encoder.ImageEncoder
import io.github.vlsergey.recommend4me.encoder.PreparedPicture
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(PictureVectors::class.java)

/**
 * THE PICTURES DOWNLOADED ANALYSED BY THE PICTURE ENCODER, A WORK OF THE QUEUE (owner, 2026-11-19: "no loop in the
 * background"), of every source apart: its pictures downloaded and not analysed by the encoder in use — what their own
 * rows tell (owner, 2026-12-15: "task arguments are not allowed") — every one's original read from the disk, decoded,
 * prepared and encoded, [BATCH] at a time, a [PORTION] a turn, a tail planned again after it ([Tasks.again]); its
 * vector kept, its original deleted unless its work keeps it (graded [PictureService.KEEP_FROM] or more), the works
 * told ([SiteItemPictureAnalysisEvent]). A picture no reader decodes is a lasting failure.
 */
@Component
class PictureVectors(
    private val stores: Stores,
    private val plugins: Plugins,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
) {
    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(KeyedKind.ANALYSE_SITE_ITEM_PICTURES) { left, reason ->
            left.work.source?.let { plan(it, reason) }
        }
    }

    /** Whether pictures are to be analysed, of any source. */
    fun running(): Boolean = stores.sources.any { tasks.due(work(it.id)) }

    /**
     * How far the analysis has got since the application started, as the work tells it at the end of every portion of
     * what it had in hand — never counted for the asking (owner, 2026-11-30: "the requests of the status cannot do
     * operations that count the works in the database").
     */
    val progress: AnalysisProgress
        get() = told

    /** What the work told last ([progress]). */
    @Volatile private var told = AnalysisProgress(0, 0, 0, null)

    /** How many pictures of every source the work found waiting after its last turn of it. */
    private val waiting = ConcurrentHashMap<String, Int>()

    /** A site's pictures downloaded: analysed after a quiet. */
    @EventListener fun downloaded(event: SiteItemPictureDownloadEvent) = plan(event.source, "pictures", event.ids.size)

    /** A site's pictures downloaded and not analysed by the encoder in use — what the data say: analysed. */
    @EventListener
    fun opened(event: SiteStoreOpenEvent) {
        val encoder = plugins.imageEncoder() ?: return
        val s = stores.source(event.source) ?: return
        if (s.pictures.queue.downloaded(encoder.id, 1).isNotEmpty()) plan(s.id, "pictures")
    }

    private fun plan(source: String, reason: String, count: Int = 1) =
        tasks.plan(work(source), Instant.now().plus(QUIET), reason, count) { analysed(source) }

    /**
     * The pictures of the [source] waiting analysed, a [PORTION] at most; of a tail left, the work planned again after
     * it.
     */
    private fun analysed(source: String) {
        val encoder = plugins.imageEncoder()
        val s = stores.source(source)
        val pictures =
            if (encoder == null || s == null) emptyList() else s.pictures.queue.downloaded(encoder.id, PORTION)
        if (encoder == null || s == null || pictures.isEmpty()) return
        val started = System.nanoTime()
        var analysed = 0
        var failed = 0
        pictures.chunked(BATCH).forEach { batch ->
            val ready = analysed(s, batch, encoder)
            analysed += ready
            failed += batch.size - ready
        }
        events.publishEvent(SiteItemPictureAnalysisEvent(source, pictures.map { it.itemId }.distinct()))
        val minutes = (System.nanoTime() - started).toDouble() / NANOS_PER_MINUTE
        waiting[source] = s.pictures.queue.downloadedCount(encoder.id)
        told = told.let {
            AnalysisProgress(
                it.analysed + analysed,
                it.failed + failed,
                waiting.values.sum(),
                (analysed + failed).takeIf { n -> n > 0 }?.let { n -> n / minutes },
            )
        }
        if (pictures.size == PORTION) tasks.again("portion")
    }

    /** The [pictures] of the source [s] decoded, prepared and encoded, their vectors kept: how many were decoded. */
    private fun analysed(s: SourceStore, pictures: List<Picture>, encoder: ImageEncoder): Int {
        val started = System.nanoTime()
        val prepared = pictures.parallelStream().map { prepared(s, it, encoder) }.toList()
        val ready = pictures.indices.filter { prepared[it] != null }
        val vectors = if (ready.isEmpty()) emptyList() else encoder.encode(ready.map { prepared[it]!! })
        val now = Instant.now()
        ready.forEachIndexed { k, i -> kept(s, pictures[i], vectors[k], encoder, now) }
        pictures.indices.filter { prepared[it] == null }.forEach { i -> undecoded(s, pictures[i]) }
        log.info(
            "{}: {} pictures analysed, {} not decoded, in {} ms",
            s.id,
            ready.size,
            pictures.size - ready.size,
            (System.nanoTime() - started) / NANOS_PER_MILLI,
        )
        return ready.size
    }

    /** The original of the picture read from the disk, decoded and prepared; null when no reader decodes it. */
    // A BOUNDARY: bytes of the web go through the readers of the formats and the encoder's preparing, and a malformed
    // picture may fail them in any way — it is a picture that cannot be decoded
    @Suppress("TooGenericExceptionCaught")
    private fun prepared(s: SourceStore, p: Picture, encoder: ImageEncoder): PreparedPicture? =
        try {
            PictureFiles.decode(Files.readAllBytes(s.files.path(p.fullFile!!)))?.let(encoder::prepare)
        } catch (e: Exception) {
            log.debug("{}: the picture {}/{} cannot be decoded: {}", s.id, p.itemId, p.position, e.message)
            null
        }

    /** The picture's [vector] kept; its original deleted unless its work keeps originals. */
    private fun kept(s: SourceStore, p: Picture, vector: FloatArray, encoder: ImageEncoder, now: Instant) {
        val keeps = (s.ratings.ofItem(p.itemId).maxOfOrNull { it.grade } ?: 0) >= PictureService.KEEP_FROM
        s.pictures.queue.saveAnalysis(
            p.itemId,
            p.position,
            vector,
            encoder.id,
            p.previewFile,
            p.fullFile.takeIf { keeps },
            now,
        )
        if (!keeps) s.files.delete(listOfNotNull(p.fullFile))
    }

    /** A picture no reader decodes: a lasting failure, its original deleted. */
    private fun undecoded(s: SourceStore, p: Picture) {
        s.pictures.saveFiles(p.itemId, p.position, p.previewFile, null)
        s.files.delete(listOfNotNull(p.fullFile))
        s.pictures.queue.saveError(p.itemId, p.position, "cannot decode", p.failures + 1, null)
    }

    private companion object {
        /** The analysis of the pictures of the [source]. */
        fun work(source: String) = Task(KeyedKind.ANALYSE_SITE_ITEM_PICTURES, source = source)

        /** Pictures per encoder run. */
        const val BATCH = 64

        /** Pictures analysed by one turn of the work: minutes, a grade and a training between. */
        const val PORTION = 1_024

        /** The quiet after pictures downloaded before they are analysed: a round's of every source at once. */
        private val QUIET: Duration = Duration.ofSeconds(5)

        /** The nanoseconds of a millisecond: a unit. */
        const val NANOS_PER_MILLI = 1_000_000

        /** The nanoseconds of a minute: a unit. */
        const val NANOS_PER_MINUTE = 60e9
    }
}

/**
 * How far the analysis of the pictures has got since the application started: [analysed] and [failed] (no reader
 * decodes them), [waiting] after its last portion — of every source as its last turn found them —, [perMinute] of that
 * portion; null of none yet.
 */
class AnalysisProgress(val analysed: Int, val failed: Int, val waiting: Int, val perMinute: Double?)
