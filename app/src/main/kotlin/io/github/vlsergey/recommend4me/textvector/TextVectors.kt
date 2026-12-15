package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.fulltext.SiteCentres
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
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
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import io.github.vlsergey.recommend4me.worklist.TakenPortion
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(TextVectors::class.java)

/** The vectors of the texts of these items of a source were written or dropped. */
data class SiteItemTextVectorChangeEvent(val source: String, val ids: List<Long>)

/**
 * Every change the vectors of the site's text fields read of the works of the [type] done
 * ([WorkStage.TEXT_FIELD_ENCODING]): the stages reading them, or waiting for them, look again.
 */
data class WorkTextVectorFillEvent(val type: String)

/**
 * THE VECTORS OF THE SITE'S TEXT FIELDS OF THE WORKS — THE FIRST OF THE TASKS OVER THE WORKS (docs/computations.md, 9
 * and 10): of every text the models read ([TextDef.block][io.github.vlsergey.recommend4me.source.TextDef.block]) and
 * those searched by meaning — not the title, whose vector would be larger than the title itself (owner, 2026-12-07) —,
 * of the text as the user corrected it, kept with its hash and the encoder that made them — a text is encoded again
 * when it or the encoder changed. THE STAGE [WorkStage.TEXT_FIELD_ENCODING] ([StagePortions]): of the works whose text
 * fields changed since it did them, of every work by an encoder of the index never seen ([start]); one task of a type
 * over every work after every other task, a [PORTION] of them a turn ([turn]) — those it did longest ago first —: the
 * texts new or changed encoded, those gone dropped, every one marked done, the works whose vectors changed dated so:
 * the stages reading them see them.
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
    private val portions: StagePortions,
    private val centres: FullTextCentres,
) : StageWork {
    override val stage
        get() = STAGE

    override val kind
        get() = KIND

    /** Whether texts are being encoded now. */
    val running: Boolean
        get() = busy

    @Volatile private var busy = false

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason ->
            val type = left.work.type ?: return@resumes
            plan(type, reason)
        }
    }

    /**
     * Of a type opened whose index of the list has its vectors by another encoder than the one of now, or a site of it
     * the full-text vectors of its texts by other centres (a new version of its plugin), every work's texts — of that
     * site's works — encoded again: what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val encoder = plugins.textEncoder() ?: return
        val type = stores.type(event.type) ?: return
        val index = lists.of(type.id)
        val with = Encoding(encoder, TextEncoding.of(type, centres))
        if (!madeBy(index, with.key) || type.sources.any { !centresCurrent(index, it.id, with.texts.of(it.id)) })
            plan(type.id, "encoder")
    }

    /** The documents of works written anew, of what the texts are made of changed: the works of it encoded. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages) plan(event.type, "items")
    }

    /** The texts of the works of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, reason: String) =
        tasks.plan(
            Task(KIND, type = typeId),
            null,
            reason,
            priority = TaskPriority.WORKS,
        ) {
            if (turn(typeId)) tasks.again(if (tasks.outranked) "yielded" else "sweep")
        }

    /**
     * ONE TURN: the next [portion] works of the [typeId] whose texts are to be encoded, encoded; whether more is left.
     * Of no encoder, none: the next task told alike. Stopped between its batches for a work the user asked for
     * ([Tasks.outranked]), none of its works marked done: the next turn takes them again, the texts it encoded found
     * encoded. /
     */
    internal fun turn(typeId: String, portion: Int = PORTION): Boolean {
        val type = stores.type(typeId)
        val encoder = plugins.textEncoder()
        if (type == null || encoder == null) return false
        val with = Encoding(encoder, TextEncoding.of(type, centres))
        madeBy(type, with.key)
        centresTold(type, with.texts)
        val taken = portions.next(STAGE, typeId, type.sources.map { it.id }, portion)
        val gaveWay = taken.works.isNotEmpty() && !done(type, with, taken)
        if (taken.works.isNotEmpty() && !gaveWay && !taken.more) events.publishEvent(WorkTextVectorFillEvent(typeId))
        return gaveWay || taken.more
    }

    /**
     * The vectors of the [type] by the encoder of [key] ([Encoding.key]): of one other than the one they were made by
     * last — never seen, or seen before another —, told so, and the stage to be done of every work again.
     */
    private fun madeBy(type: TypeStore, key: String) {
        val index = lists.of(type.id)
        if (madeBy(index, key)) return
        val now = Instant.now()
        index.stages.changed(VECTORS_SINCE, now)
        index.stages.changed(vectorsBy(key), now)
        portions.require(STAGE, type.id, type.sources.map { it.id })
    }

    /**
     * Of every site of the [type] whose texts' full-text vectors are of other centres than told before — a new version
     * of its plugin —, told so, and the stage to be done of every work of that site again: its texts searched by
     * meaning made anew of their vectors kept, no model run.
     */
    private fun centresTold(type: TypeStore, texts: TextEncoding) {
        val index = lists.of(type.id)
        val anew = type.sources.filter { !centresCurrent(index, it.id, texts.of(it.id)) }
        if (anew.isEmpty()) return
        val now = Instant.now()
        anew.forEach { s ->
            index.stages.changed(FULL_TEXT_SINCE + s.id, now)
            index.stages.changed(fullTextBy(s.id, texts.of(s.id)), now)
        }
        portions.require(STAGE, type.id, anew.map { it.id })
    }

    /**
     * Of the items [keys] of the [type], the texts new or changed encoded by the [encoder], those gone dropped, every
     * item marked done, those whose vectors changed dated so ([StagePortions.made]); committed. False, nothing marked
     * done, of a turn that gave way to a work the user asked for ([Tasks.outranked]).
     */
    private fun done(type: TypeStore, encoder: Encoding, taken: TakenPortion): Boolean {
        val started = System.currentTimeMillis()
        val keys = taken.keys
        busy = true
        val changed =
            try {
                keys.groupBy({ it.source }, { it.id }).flatMap { (source, ids) ->
                    type.source(source)?.let { encoded(it, encoder, ids) { tasks.outranked } }.orEmpty()
                }
            } finally {
                busy = false
            }
        // Of a turn that gave way, the works not marked done — met again, their texts found encoded — but those encoded
        // anew dated all the same: the next turn finds them unchanged
        val gaveWay = tasks.outranked
        if (!gaveWay) portions.done(STAGE, type.id, taken, keys)
        portions.made(STAGE, type.id, changed, taken.at)
        lists.of(type.id).commit()
        log.info(
            "{}: the texts of {} works held, of {} encoded anew, in {} ms{}",
            type.id,
            keys.size,
            changed.size,
            System.currentTimeMillis() - started,
            if (gaveWay) ", given way to a work asked for" else "",
        )
        return !gaveWay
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
        val scan = TextScan(store, ids, encoder.id, with.texts.of(store.id))
        val gone = scan.gone()
        gone.forEach { (id, key) ->
            store.textVectors.delete(id, key)
            store.parts.fullText.forgetText(id, key)
        }
        if (gone.isNotEmpty())
            events.publishEvent(SiteItemTextVectorChangeEvent(store.id, gone.map { it.first }.distinct()))
        val (changed, made) = scan.todo.partition { it.vector }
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
        // The texts whose vectors are made and whose full-text vectors are not, of a centre of a new version of the
        // site's plugin: nothing the models or the index read changed
        for (batch in made.chunked(BATCH)) {
            if (giveWay()) break
            searched.keepMade(store, batch, with.texts)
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
     * stages of the index of the list are the background's: it finds them encoded.
     */
    fun encodeOwn(items: Collection<ItemKey>) {
        val encoder = plugins.textEncoder() ?: return
        items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
            stores.source(source)?.let { s ->
                encoded(s, Encoding(encoder, TextEncoding(mapOf(s.id to centres.of(s)))), ids)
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
        /** The task of the queue encoding the works' texts. */
        private val KIND = KeyedKind.ENCODE_SITE_ITEM_TEXTS

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.TEXT_FIELD_ENCODING

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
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
 * every site, told apart by the site ([centresTold]).
 */
private class Encoding(val encoder: TextEncoder, val texts: TextEncoding) {
    /** What the vectors are made by: a change of it makes every text again. */
    val key: String
        get() = encoder.id + "|$READ"
}

/** Whether the full-text vectors of the texts of the [source] are made by its [centres] since they were last told. */
private fun centresCurrent(index: ListIndex, source: String, centres: SiteCentres): Boolean =
    index.stages.since(fullTextBy(source, centres)).let {
        it != null && it == index.stages.since(FULL_TEXT_SINCE + source)
    }

/** What the index of the list tells of since when the texts of a source are to be made by its centres of now. */
private const val FULL_TEXT_SINCE = "textsFullText:"

/** What the index of the list tells of since when the texts of the [source] were made by its [centres]. */
private fun fullTextBy(source: String, centres: SiteCentres) = "textsFullTextBy:$source|${centres.textsKey}"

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
