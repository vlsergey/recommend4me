package io.github.vlsergey.recommend4me.part

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.ListIndex
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(PartVectors::class.java)

/**
 * THE VECTORS OF THE CHAPTERS — A TASK OVER THE CHAPTERS OF A SOURCE (owner, 2026-12-15: "move the work of the
 * vectorization of the chapters from the works to the chapters"; "the marked and the unmarked no longer told apart, the
 * rule as of the other works: chosen by the times, ordered by the times"): the text of every part encoded window by
 * window — a vector for every few hundred words, so a chapter is a set of vectors and one scene unlike the rest is not
 * averaged away —, what the search by meaning finds a passage by, and the tags by the work's own text too. A part is
 * due when its text changed after its vectors were written ([PartVectorRepository.due]: the one waiting longest first),
 * or when they were written before the date the encoding of now is required after — another encoder ([madeBy]), another
 * centre of the source's full-text vectors ([centreSince]); a [PORTION] of them a turn, planned again while more are
 * due, after every other work of the queue. Written, a part is dated encoded as its text was read.
 */
@Service
class PartVectors(
    private val stores: Stores,
    private val plugins: Plugins,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val centres: FullTextCentres,
) {
    @Volatile private var busy = false

    fun running(): Boolean = busy

    /** The texts of the chapters of items written: their parts encoded. */
    @EventListener fun chaptersWritten(event: SiteItemChapterChangeEvent) = plan(event.source, "parts")

    // What the last run of the application left undone of it: planned again by the queue at its start — one of no
    // source, of every source of its type, or of every source
    init {
        tasks.resumption.resumes(KeyedKind.ENCODE_SITE_ITEM_CHAPTERS) { left, reason ->
            val sources =
                left.work.source?.let(::listOf)
                    ?: (left.work.type?.let(stores::type)?.let(::listOf) ?: stores.types).flatMap { type ->
                        type.sources.map { it.id }
                    }
            sources.forEach { plan(it, reason) }
        }
    }

    /** A site opened with parts waiting to be encoded since their texts changed: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        if (stores.source(event.source)?.parts?.windows?.anyWaiting() == true) plan(event.source, "start")
    }

    /**
     * Of a type opened whose chapters were encoded by another encoder than the one of now — or never told by which —,
     * every source of it planned, its chapters due again; of a source whose centre is another than the chapters' were
     * made by (a new version of its plugin), that source: what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val encoder = plugins.textEncoder() ?: return
        val type = stores.type(event.type) ?: return
        val index = lists.of(type.id)
        type.sources.forEach { s ->
            val encoding = Encoding(encoder, centres.of(s).chapters)
            if (!madeBy(index, encoding) || !centreCurrent(index, s.id, encoding.centre)) plan(s.id, "encoder")
        }
    }

    /**
     * Since when the windows of the chapters of the type [typeId] are of the [encoder] of now: what the tags by a
     * work's text hold the windows it has against.
     */
    fun windowsSince(typeId: String, encoder: TextEncoder): Instant = windowsSince(lists.of(typeId), encoder.windowsId)

    /** The chapters of the [source] planned, for the [reason]: after every other work of the queue. */
    private fun plan(source: String, reason: String) =
        tasks.plan(
            Task(KeyedKind.ENCODE_SITE_ITEM_CHAPTERS, source = source),
            null,
            reason,
            priority = TaskPriority.WORKS,
        ) {
            if (turn(source)) tasks.again(if (tasks.outranked) "yielded" else "sweep")
        }

    /**
     * ONE TURN: of the parts of the [source] due, the next [PORTION] encoded; whether more is left. Stopped between its
     * batches for a work the user asked for ([Tasks.outranked]): the parts it did not reach are due still, and the next
     * turn takes them.
     */
    private fun turn(source: String): Boolean {
        val s = stores.source(source)
        val type = s?.let { stores.type(it.type) }
        val textEncoder = plugins.textEncoder()
        if (s == null || type == null || textEncoder == null) return false
        val encoding = Encoding(textEncoder, centres.of(s).chapters)
        val due = s.parts.windows.due(PORTION, encodingOf(lists.of(type.id), s.id, encoding))
        // Of what it is to be already: dated so, nothing made
        s.parts.windows.encoded(due.filter { !it.waits }.map { Triple(it.itemId, it.partId, it.hash) }, Instant.now())
        return due.isNotEmpty() && (encodeAll(s, due.filter { it.waits }, encoding) || due.size >= PORTION)
    }

    /**
     * Every part of the [waiting] of the [s] encoded, a batch after another; whether it gave way to a work the user
     * asked for ([Tasks.outranked]) before the end — stopped between its batches as the application stops too.
     */
    private fun encodeAll(s: SourceStore, waiting: List<PartWaiting>, encoder: Encoding): Boolean {
        var gaveWay = false
        val encoding = ChapterEncoding(encoder)
        try {
            val batches = encoding.batchesOf(s, waiting)
            val progress = LoggedProgress(log, "the batches of chapters of ${s.id} encoded", batches.size.toLong())
            val each = batches.iterator()
            while (!tasks.stopping && !gaveWay && each.hasNext()) {
                busy = true
                encoding.encode(each.next())
                progress.advance()
                gaveWay = tasks.outranked
            }
            progress.endedIfLong()
            log.info("{}: the chapters encoded, in ms: {}", s.id, encoding.told())
        } finally {
            busy = false
        }
        return gaveWay
    }

    private companion object {
        /**
         * The parts a turn encodes: a turn of seconds, the queue held minutes at most (user, 2026-11-17), a part of a
         * work being a few thousand words.
         */
        const val PORTION = 200
    }
}

/**
 * What the chapters of the [source] of the [index] are encoded by now, by the [encoding]: told it, of one other than
 * told before — the chapters encoded before due again; of the source's centre other than told before, the source's.
 */
private fun encodingOf(index: ListIndex, source: String, encoding: Encoding): PartEncoding {
    if (!madeBy(index, encoding)) {
        val now = Instant.now()
        index.stages.changed(WINDOWS_SINCE, now)
        index.stages.changed(windowsBy(encoding), now)
        index.commit()
    }
    return PartEncoding(
        windowsSince(index, encoding.encoder.windowsId),
        encoding.centre.key,
        maxOf(index.stages.since(WINDOWS_SINCE) ?: Instant.EPOCH, centreSince(index, source, encoding.centre)),
    )
}

/**
 * Since when the full-text vectors of the chapters of the [source] are to be made by the [centre]: of one other than
 * told before — a new version of the site's plugin —, now, told so.
 */
private fun centreSince(index: ListIndex, source: String, centre: FullTextCentre): Instant {
    if (!centreCurrent(index, source, centre)) {
        val now = Instant.now()
        index.stages.changed(FULL_TEXT_SINCE + source, now)
        index.stages.changed(fullTextBy(source, centre), now)
        index.commit()
    }
    return index.stages.since(FULL_TEXT_SINCE + source) ?: Instant.EPOCH
}

/** Whether the full-text vectors of the chapters of the [source] are made by the [centre] since it was last told. */
private fun centreCurrent(index: ListIndex, source: String, centre: FullTextCentre): Boolean =
    index.stages.since(fullTextBy(source, centre)).let {
        it != null && it == index.stages.since(FULL_TEXT_SINCE + source)
    }

/** What the index of the list tells of since when the chapters of a source are to be made by the centre of now. */
private const val FULL_TEXT_SINCE = "chaptersFullText:"

/** What the index of the list tells of since when the chapters of the [source] were made by the [centre]. */
private fun fullTextBy(source: String, centre: FullTextCentre) = "chaptersFullTextBy:$source|${centre.key}"

/** Whether the chapters of the [index] are encoded by the [encoder] of now since it was last told to make them. */
private fun madeBy(index: ListIndex, encoder: Encoding): Boolean =
    index.stages.since(windowsBy(encoder)).let { it != null && it == index.stages.since(WINDOWS_SINCE) }

/** What the index of the list tells of since when every chapter is to be encoded by the encoding of now. */
private const val WINDOWS_SINCE = "windows"

/** What the index of the list tells of since when the chapters were encoded by an encoding: the key of it after. */
private const val WINDOWS_BY = "windowsBy:"

/**
 * What the index of the list tells of since when the chapters were encoded by the [encoder], when last told: its
 * windows and the centre of its full-text vectors — a new one of either makes every chapter again.
 */
private fun windowsBy(encoder: Encoding) = WINDOWS_BY + encoder.key

/**
 * Since when the windows of the chapters of the [index] are by the encoder of the windows [id]: the earliest of the
 * encodings told of it ([windowsBy]) after the last told of another — a part encoded before was encoded by another; of
 * none told, now.
 */
private fun windowsSince(index: ListIndex, id: String): Instant {
    val told = index.stages.sinceOf(WINDOWS_BY)
    val own = { key: String ->
        val encoding = key.removePrefix(WINDOWS_BY)
        encoding == id || encoding.startsWith("$id|fullText:")
    }
    val other = told.filterKeys { !own(it) }.values.maxOrNull() ?: Instant.EPOCH
    val since = told.filter { (key, at) -> own(key) && at > other }.values.minOrNull()
    return since ?: Instant.now()
}
