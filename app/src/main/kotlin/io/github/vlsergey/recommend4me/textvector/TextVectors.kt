package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.SiteItemStage
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.ListIndex
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TextVectors::class.java)

/** The vectors of the texts of these items of a source were written or dropped. */
data class SiteItemTextVectorChangeEvent(val source: String, val ids: List<Long>)

/**
 * THE VECTORS OF THE SITE'S TEXT FIELDS OF ITS ITEMS — A TASK OVER THE ITEMS OF A SOURCE (owner, 2026-12-16: "should
 * listen to the original events of the change of the sites' data", not to the index of the list): of every text the
 * models read ([TextDef.block][io.github.vlsergey.recommend4me.source.TextDef.block]) and those searched by meaning —
 * not the title, whose vector would be larger than the title itself (owner, 2026-12-07) —, of the text as the user
 * corrected it, kept with its hash and the encoder that made them — a text is encoded again when it or the encoder
 * changed. An item is due by the dates of its own row ([SiteItemStage.TEXT_FIELD_ENCODING]): its texts dated after the
 * work did it — the one waiting longest first —, or done never or before the encoder of now ([madeBy]); a [PORTION] of
 * them a turn ([turn]), planned again while more are due, after every other work of the queue: the texts new or changed
 * encoded, those gone dropped, every item dated done as its texts were read, those whose vectors changed dated so
 * ([WorkDatum.TEXT_FIELD_VECTORS]) — the index of the list brings it in, and the stages over the works reading it see
 * it.
 *
 * A WORK THE USER OPENS — its card or its page — has its texts encoded on the spot ([encodeOwn]).
 */
@Service
class TextVectors(
    private val stores: Stores,
    private val plugins: Plugins,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
    private val searched: SearchedTexts,
    private val lists: ListIndexes,
    private val indexing: ListIndexing,
    private val centres: FullTextCentres,
) {
    /** Whether texts are being encoded now. */
    val running: Boolean
        get() = busy

    @Volatile private var busy = false

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /**
     * Of a type opened whose index of the list has its vectors by another encoder than the one of now, every item's
     * texts encoded again: what the data say, nothing for the start itself. The sites' centres of the full-text vectors
     * come with a version of the application alone, their texts' full-text vectors made anew by its migration.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val encoder = plugins.textEncoder() ?: return
        val type = stores.type(event.type) ?: return
        val with = Encoding(encoder, TextEncoding.of(type, centres))
        if (!madeBy(lists.of(type.id), with.key)) type.sources.forEach { plan(it.id, "encoder") }
    }

    /** A site opened with items whose texts wait to be encoded: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        if (s.itemStages.due(STAGE, 1, required(s)).isNotEmpty()) plan(s.id, "start")
    }

    /** What a site says of its items written: their texts encoded. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(event.source, "items")

    /** The texts of the items of the [source] planned, for the [reason]: after every other work of the queue. */
    private fun plan(source: String, reason: String) =
        tasks.plan(
            Task(KIND, source = source),
            null,
            reason,
            priority = TaskPriority.WORKS,
        ) {
            if (turn(source)) tasks.again(if (tasks.outranked) "yielded" else "sweep")
        }

    /**
     * ONE TURN: the next [PORTION] items of the [source] whose texts are to be encoded, encoded; whether more is left.
     * Of no encoder, none. Stopped between its batches for a work the user asked for ([Tasks.outranked]), none of its
     * items dated done: the next turn takes them again, the texts it encoded found encoded.
     */
    internal fun turn(source: String): Boolean {
        val s = stores.source(source)
        val type = s?.let { stores.type(it.type) }
        val encoder = plugins.textEncoder()
        if (s == null || type == null || encoder == null) return false
        val with = Encoding(encoder, TextEncoding.of(type, centres))
        madeBy(type, with.key)
        val at = Instant.now()
        val due = s.itemStages.due(STAGE, PORTION, required(s)).map { it.id }
        return due.isNotEmpty() && (!done(s, with, due, at) || due.size >= PORTION)
    }

    /**
     * Of the items [ids] of the source [s], the texts new or changed encoded by [with], those gone dropped, every item
     * dated done of what it was [at], those whose vectors changed dated so. False, nothing dated done, of a turn that
     * gave way to a work the user asked for ([Tasks.outranked]).
     */
    private fun done(s: SourceStore, with: Encoding, ids: List<Long>, at: Instant): Boolean {
        val started = System.currentTimeMillis()
        busy = true
        val changed =
            try {
                encoded(s, with, ids) { tasks.outranked }.map { it.id }
            } finally {
                busy = false
            }
        // Of a turn that gave way, the items not dated done — met again, their texts found encoded — but those encoded
        // anew dated all the same: the next turn finds them unchanged
        val gaveWay = tasks.outranked
        if (!gaveWay) s.itemStages.done(STAGE, ids, at)
        indexing.itemsChanged(s, changed, STAGE.output, REASON)
        log.info(
            "{}: the texts of {} items held, of {} encoded anew, in {} ms{}",
            s.id,
            ids.size,
            changed.size,
            System.currentTimeMillis() - started,
            if (gaveWay) ", given way to a work asked for" else "",
        )
        return !gaveWay
    }

    /** The date the texts of the source [s] are to be encoded after: since the encoder of now. */
    private fun required(s: SourceStore): Instant = lists.of(s.type).stages.since(VECTORS_SINCE) ?: Instant.EPOCH

    /**
     * The vectors of the [type] by the encoder of [key] ([Encoding.key]): of one other than the one they were made by
     * last — never seen, or seen before another —, told so: every item's texts to be encoded again.
     */
    private fun madeBy(type: TypeStore, key: String) {
        val index = lists.of(type.id)
        if (madeBy(index, key)) return
        val now = Instant.now()
        index.stages.changed(VECTORS_SINCE, now)
        index.stages.changed(vectorsBy(key), now)
        index.commit()
    }

    /**
     * The texts of the items [ids] of the source [store] encoded by [with] where new or changed, each read whole, and
     * kept with their full-text vectors ([SearchedTexts]), a batch at a time; those gone dropped. The items whose
     * vectors changed.
     */
    private fun encoded(
        store: SourceStore,
        with: Encoding,
        ids: List<Long>,
        giveWay: () -> Boolean = { false },
    ): List<ItemKey> {
        val encoder = with.encoder
        val scan = TextScan(store, ids, encoder.id)
        val gone = scan.gone()
        gone.forEach { (id, key) ->
            store.textVectors.delete(id, key)
            store.parts.fullText.forgetText(id, key)
        }
        if (gone.isNotEmpty())
            events.publishEvent(SiteItemTextVectorChangeEvent(store.id, gone.map { it.first }.distinct()))
        val changed = scan.todo
        val progress =
            LoggedProgress(log, "${store.id}: the texts of ${ids.size} items encoded", scan.todo.size.toLong())
        for (batch in changed.chunked(BATCH)) {
            if (giveWay()) break
            // The vectors kept first: a vector kept anew forgets the full-text vector made before
            val vectors = encoder.encode(batch.map { it.text })
            batch.forEachIndexed { i, t ->
                vectors[i]?.let { store.textVectors.save(t.itemId, t.key, encoder.id, t.hash, it) }
            }
            searched.keep(store, batch, vectors, with.texts)
            events.publishEvent(SiteItemTextVectorChangeEvent(store.id, batch.map { it.itemId }.distinct()))
            progress.advance(batch.size.toLong())
        }
        progress.endedIfLong()
        return (changed.map { it.itemId } + gone.map { it.first }).distinct().map { ItemKey(store.id, it) }
    }

    /**
     * THE TEXTS OF A WORK THE USER OPENS, ENCODED ON THE SPOT (owner, 2026-11-19: "when we open the page, I want to
     * begin marking; as I mark, the chances change all the time; so I need a method that computes the vectors if there
     * are none yet and keeps them"): the texts new or changed of the [items] encoded now, on the caller's thread — a
     * request's —, and kept, those gone dropped; the work's chances and expectation made of them at once. The second
     * computation of a request ([Requests][io.github.vlsergey.recommend4me.task.Requests]): a work's few texts. The
     * vectors that changed dated so, as the background's would: it finds them encoded.
     */
    fun encodeOwn(items: Collection<ItemKey>) {
        val encoder = plugins.textEncoder() ?: return
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            stores.source(source)?.let { s ->
                val changed = encoded(s, Encoding(encoder, TextEncoding(mapOf(s.id to centres.of(s.id)))), ids)
                indexing.itemsChanged(s, changed.map { it.id }, STAGE.output, REASON)
            }
        }
    }

    /**
     * The vector of a search line as a query; null without a text encoder. THE ONE COMPUTATION ON THE THREAD OF A
     * REQUEST ([io.github.vlsergey.recommend4me.task.Requests]): the search of the line asked for is the answer itself,
     * there is nothing to answer before it; one short line through the encoder, milliseconds, out of the queue.
     */
    fun query(line: String): FloatArray? =
        plugins.textEncoder()?.encode(listOf(line), io.github.vlsergey.recommend4me.encoder.TextKind.QUERY)?.first()

    companion object {
        /** The task of the queue encoding the items' texts. */
        private val KIND = KeyedKind.ENCODE_SITE_ITEM_TEXTS

        /** What it is of a site's item, by the dates of its row. */
        private val STAGE = SiteItemStage.TEXT_FIELD_ENCODING

        /** The reason the writing of the index of the list is planned for, of vectors changed. */
        private const val REASON = "texts"

        /** The items a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /**
         * Every text of the source's items the models read, by its key, with the block of the models' input it is and
         * the key of its label: every text that has vectors — those of the source's own blocks, those searched by
         * meaning.
         */
        fun blocks(source: String, schema: SourceSchema): Map<String, Pair<String, String>> =
            schema.texts
                .filter { it.block != null || it.searchByMeaning }
                .associate { it.key to ((it.block ?: "text:${it.key}") to I18nKeys.textLabel(source, it.key)) }

        /** The key of the label of the title among the texts a search finds a work by: "standard:text.title". */
        val TITLE_LABEL = I18nKeys.qualified(I18nKeys.STANDARD, "text.title")

        /**
         * Texts per encoder call; their windows share batches of the graph, sorted by length among them: of a few, the
         * graph's batches ran half full.
         */
        private const val BATCH = 128
    }
}

/**
 * The encoder of the texts, and what the texts searched by meaning are made of beside their vectors — the centres of
 * every site.
 */
private class Encoding(val encoder: TextEncoder, val texts: TextEncoding) {
    /** What the vectors are made by: a change of it makes every text again. */
    val key: String
        get() = encoder.id + "|$READ"
}

/**
 * Whether the vectors of the [index] are made by the encoder of [key] since they were last told to be made anew: told
 * then, not before another (the encoder of the tests changed and changed back).
 */
private fun madeBy(index: ListIndex, key: String): Boolean =
    index.stages.since(vectorsBy(key)).let { it != null && it == index.stages.since(VECTORS_SINCE) }

/** What the index of the list tells of since when the vectors are to be made by the encoder of now. */
private const val VECTORS_SINCE = "vectors"

/**
 * How a text is read: whole, one vector a text, no windows (owner, 2026-11-27). A text read otherwise before is marked
 * to be encoded again by the migration of its file (V44); a new way of reading looks at every work's texts again.
 */
private const val READ = "whole"

/** What the index of the list tells of since when the vectors were made by [key] ([Encoding.key]), when last told. */
private fun vectorsBy(key: String) = "vectorsBy:$key"
