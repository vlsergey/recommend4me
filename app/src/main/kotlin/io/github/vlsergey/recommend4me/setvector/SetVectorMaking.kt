package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.DueItem
import io.github.vlsergey.recommend4me.item.SiteItemStage
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.picture.SiteItemPictureAnalysisEvent
import io.github.vlsergey.recommend4me.source.SiteStoreOpenEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(SetVectorMaking::class.java)

/**
 * THE MAKING OF THE SETS' VECTORS ([SetVectors]) — A TASK OVER THE ITEMS OF A SOURCE (owner, 2026-11-21: "a
 * self-evident decomposition of dependencies"; 2026-12-16: what is made of a site's data listens to the change of the
 * site's data, not to the index of the list): of the items whose reviews or pictures changed after it did them
 * ([SiteItemStage.SET_VECTOR_MAKING]; the one waiting longest first), that it never did, or did before the directions
 * were of another encoder than the one in use ([opened]); a [PORTION] of them a turn ([turn]), planned again while more
 * are due, after every other work of the queue: of every kind of set, each item's set made of its members now and kept,
 * every item dated done as its data were read, those whose set came out other dated so
 * ([io.github.vlsergey.recommend4me.worklist.WorkDatum.SET_VECTORS]) — the index of the list brings it in, and the
 * fields and the expectations read them.
 *
 * THE DIRECTIONS ARE A CONSTANT of every content type and kind of set ([SetDirections]): the sets made by those of
 * before are asked to be made again by the migration of the version of the application bringing others, and every
 * item's set by those of another encoder of the members chosen ([typeOpened]). The members of the sets are read by
 * [SetMembers].
 */
@Service
class SetVectorMaking(
    private val stores: Stores,
    private val sets: SetMembers,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
    private val lists: ListIndexes,
) {
    /** Whether the vectors of some source's sets are to be made. */
    fun running(): Boolean = stores.types.any { type -> type.sources.any { tasks.due(task(it.id)) } }

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason -> left.work.source?.let { plan(it, reason) } }
    }

    /** A site opened with items whose sets wait to be made: planned — what the data say. */
    @EventListener
    fun siteOpened(event: SiteStoreOpenEvent) {
        val s = stores.source(event.source) ?: return
        val type = stores.type(s.type) ?: return
        if (s.itemStages.due(STAGE, 1, required(type)).isNotEmpty()) plan(s.id, "start")
    }

    /** What a site says of its items written — their reviews among it —: their sets made. */
    @EventListener fun itemsWritten(event: SiteItemWriteEvent) = plan(event.source, "items")

    /** The pictures of items analysed: their sets of screenshots made. */
    @EventListener fun picturesAnalysed(event: SiteItemPictureAnalysisEvent) = plan(event.source, "pictures")

    /**
     * Of a type opened whose sets were made by encoders of their members other than those in use — a model of the
     * pictures or the texts chosen since —: every set made again, by the directions of the encoders in use. What the
     * data say, nothing for the start itself.
     */
    @EventListener
    fun typeOpened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        val encoders = SetKind.entries.joinToString("|") { sets.encoderOf(it).orEmpty() }
        val index = lists.of(type.id)
        val since = index.stages.since(SETS_SINCE)
        if (since != null && index.stages.since(setsBy(encoders)) == since) return
        val now = Instant.now()
        index.stages.changed(SETS_SINCE, now)
        index.stages.changed(setsBy(encoders), now)
        index.commit()
        type.sources.forEach { plan(it.id, "encoder") }
    }

    /** The sets of the items of the [source] planned, for the [reason]. */
    private fun plan(source: String, reason: String) =
        tasks.plan(task(source), null, reason, priority = TaskPriority.WORKS) {
            if (turn(source)) tasks.again("sweep")
        }

    /** ONE TURN: the next [PORTION] items of the [source] whose sets are to be made, made; whether more is left. */
    private fun turn(source: String): Boolean {
        val s = stores.source(source)
        val type = s?.let { stores.type(it.type) }
        if (s == null || type == null) return false
        val required = required(type)
        val at = Instant.now()
        val due = s.itemStages.due(STAGE, PORTION, required)
        if (due.isNotEmpty()) {
            val made = made(type, s, due, required)
            s.itemStages.done(STAGE, due.map { it.id }, at)
            // The model and the index of the list learn the new vectors as they come, a portion at a time
            if (made.isNotEmpty()) events.publishEvent(SiteItemSetVectorChangeEvent(s.id, made))
        }
        return due.size >= PORTION
    }

    /** The date the sets of the [type] are to be made after: since the encoders of the members are those in use. */
    private fun required(type: TypeStore): Instant = lists.of(type.id).stages.since(SETS_SINCE) ?: Instant.EPOCH

    /**
     * The sets of the [due] items of the source [s] made and kept: the items whose set came out other. An item's set of
     * a kind is made again when what it is made of changed ([SetKind.datum]) after it was made, when it never was, or
     * when it was made before the date [required] — not when only another kind's data did.
     */
    private fun made(type: TypeStore, s: SourceStore, due: List<DueItem>, required: Instant): List<Long> {
        val started = System.currentTimeMillis()
        val dates = s.changes.of(due.map { it.id })
        val made = HashSet<Long>()
        SetKind.entries.forEach { kind ->
            val encoder = sets.encoderOf(kind) ?: return@forEach
            // The directions kept of the encoder in use; the sizes of the items asked read by their keys
            val embedding = type.setDirections.find(kind)?.takeIf { it.encoder == encoder } ?: return@forEach
            val asked =
                due.filter { d ->
                        val done = d.done
                        done == null || done < required || dates[d.id]?.get(kind.datum)?.let { it > done } == true
                    }
                    .map { it.id }
            if (asked.isNotEmpty()) made += made(s, kind, embedding, sets.sizesOf(s, kind, encoder, asked), asked)
        }
        log.info(
            "{}: the sets of {} items made in {} ms, {} of them anew",
            s.id,
            due.size,
            System.currentTimeMillis() - started,
            made.size,
        )
        return made.toList()
    }

    /**
     * Of the source [s], the vectors of the sets of [kind] of the items [ids] that have members made: those whose
     * vector came out other than the one kept.
     */
    private fun made(
        s: SourceStore,
        kind: SetKind,
        embedding: KeptDirections,
        all: Map<Long, Int>,
        ids: List<Long>,
    ): Set<Long> {
        val have = ids.mapNotNull { id -> all[id]?.takeIf { it > 0 }?.let { id to it } }.toMap()
        return have.keys.chunked(CHUNK).flatMapTo(HashSet()) { chunk -> save(s, kind, embedding, have, chunk) }
    }

    /**
     * The vectors of the sets of [kind] of the items [ids] made and kept, each with the size [have] of its set: the
     * items whose vector came out other than the one kept.
     */
    private fun save(
        s: SourceStore,
        kind: SetKind,
        embedding: KeptDirections,
        have: Map<Long, Int>,
        ids: List<Long>,
    ): List<Long> {
        val made = sets.members(s, kind, embedding.encoder, ids)
        return ids.filter { id ->
            embedding.embedding.of(made[id].orEmpty())?.let {
                s.setVectors.save(id, kind, embedding.id, have.getValue(id), it)
            } == true
        }
    }

    companion object {
        private const val CHUNK = 200

        /** The items a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        private const val PORTION = 1000

        /** The task of the queue making the items' sets' vectors. */
        private val KIND = KeyedKind.MAKE_SITE_ITEM_SET_VECTORS

        /** What it is of a site's item, by the dates of its row. */
        private val STAGE = SiteItemStage.SET_VECTOR_MAKING

        /** What the index of the list tells of since when the sets are to be made by the encoders in use. */
        private const val SETS_SINCE = "sets"

        /** What the index of the list tells of since when the sets were made by the [encoders], when last told. */
        private fun setsBy(encoders: String) = "setsBy:$encoders"

        private fun task(source: String) = Task(KIND, source = source)
    }
}
