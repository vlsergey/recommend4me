package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.TypeStoreOpenEvent
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.NextWorks
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import io.github.vlsergey.recommend4me.worklist.TakenPortion
import io.github.vlsergey.recommend4me.worklist.WorkDocumentWriteEvent
import io.github.vlsergey.recommend4me.worklist.WorkStage
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(SetVectorMaking::class.java)

/**
 * Every change the sets read of the works of the [scope] of the [type] done ([WorkStage.SET_VECTOR_MAKING]): the stages
 * reading them, or waiting for them, look again.
 */
data class WorkSetVectorFillEvent(val type: String, val scope: WorkScope)

/**
 * THE MAKING OF THE SETS' VECTORS ([SetVectors]) — THE STAGE [WorkStage.SET_VECTOR_MAKING] OF THE TASKS OVER THE WORKS
 * ([StagePortions]; owner, 2026-11-21: "a self-evident decomposition of dependencies"): of the works whose chapters'
 * windows, reviews or pictures changed since it did them — the windows done of them first —, of every work of a type
 * whose directions are of another encoder than the one in use ([start]); a task of the marked and rated works, and one
 * of the others after every other task, a [PORTION] of them a turn ([turn]) — the highest expected first, from where
 * the last turn left —: of every kind of set, each work's set made of its members now and kept, every work marked done,
 * those whose set was made dated so: the fields and the expectations read them.
 *
 * THE DIRECTIONS ARE FITTED ONCE per content type, on a sample of its catalogue, and kept ([SetDirections]); the
 * members of the sets are read by [SetMembers].
 */
@Service
class SetVectorMaking(
    private val stores: Stores,
    private val sets: SetMembers,
    private val directions: SetDirections,
    private val events: ApplicationEventPublisher,
    private val tasks: Tasks,
    private val lists: ListIndexes,
    private val portions: StagePortions,
) : StageWork {
    override val stage
        get() = STAGE

    override val kind
        get() = KIND

    /** Whether the vectors of some type's sets are to be made. */
    fun running(): Boolean = stores.types.any { type -> WorkScope.entries.any { tasks.due(task(type.id, it)) } }

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason ->
            val type = left.work.type ?: return@resumes
            val scopes = left.work.works?.let(::listOf) ?: WorkScope.entries
            scopes.forEach { plan(type, it, reason) }
        }
    }

    /** The documents of works written anew, of what their sets are made of changed: their sets made. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages)
            WorkScope.entries.forEach {
                plan(event.type, it, "items")
            }
    }

    /**
     * Of a type opened whose sets' directions were fitted by another encoder than the one in use — a model of the
     * pictures or the texts chosen since — every set made again: what the data say, nothing for the start itself.
     */
    @EventListener
    fun opened(event: TypeStoreOpenEvent) {
        val type = stores.type(event.type) ?: return
        val other =
            SetKind.entries.any { kind ->
                val encoder = sets.encoderOf(kind)
                val kept = type.embeddings.find(kind)?.encoder
                encoder != null && kept != null && kept != encoder
            }
        if (!other) return
        portions.require(STAGE, type.id, type.sources.map { it.id })
        WorkScope.entries.forEach { plan(type.id, it, "setsGrew") }
    }

    /** The sets of the works of the [scope] of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, scope: WorkScope, reason: String) =
        tasks.plan(task(typeId, scope), null, reason, priority = NextWorks.priority(scope)) {
            if (turn(typeId, scope)) tasks.again("sweep")
        }

    /**
     * ONE TURN: the next [portion] works of the [scope] of the [typeId] whose sets are to be made, made; whether more
     * is left.
     */
    internal fun turn(typeId: String, scope: WorkScope, portion: Int = PORTION): Boolean {
        val type = stores.type(typeId) ?: return false
        val taken = portions.next(STAGE, typeId, type.sources.map { it.id }, scope, portion)
        if (taken.works.isNotEmpty()) {
            made(type, scope, taken)
            if (!taken.more) events.publishEvent(WorkSetVectorFillEvent(typeId, scope))
        }
        return taken.more
    }

    /**
     * The sets of the [taken] works of the [scope] of the [type] made and kept, dated so; committed, told. A work's set
     * of a kind is made again when what it is made of changed ([SetKind.datum]) — of a work never done, everything —,
     * or when the stage is required of it ([TakenWork.required]), not when only another kind's data did.
     */
    private fun made(type: TypeStore, scope: WorkScope, taken: TakenPortion) {
        val started = System.currentTimeMillis()
        val items = taken.works
        val made = HashSet<ItemKey>()
        SetKind.entries.forEach { kind ->
            val encoder = sets.encoderOf(kind) ?: return@forEach
            // The members of every source counted for the directions; the sizes of the works taken read by their keys
            val embedding = directions.inUse(type, kind, encoder) ?: return@forEach
            val asked =
                items.filter { it.required || kind.datum in it.changed }.groupBy({ it.key.source }, { it.key.id })
            type.sources.forEach { s ->
                asked[s.id]?.let { ids -> made += made(s, kind, embedding, sets.sizesOf(s, kind, encoder, ids), ids) }
            }
        }
        portions.done(STAGE, type.id, taken, taken.keys)
        portions.made(STAGE, type.id, made, taken.at)
        lists.of(type.id).commit()
        // The model learns the new vectors as they come, a portion at a time
        if (made.isNotEmpty()) events.publishEvent(SiteItemSetVectorChangeEvent(type.id, made.size))
        log.info(
            "{}: the sets of {} {} works made in {} ms, {} of them of members",
            type.id,
            items.size,
            scope.value,
            System.currentTimeMillis() - started,
            made.size,
        )
    }

    /** Of the source [s], the vectors of the sets of [kind] of the works [ids] that have members made: those works. */
    private fun made(
        s: SourceStore,
        kind: SetKind,
        embedding: StoredEmbedding,
        all: Map<Long, Int>,
        ids: List<Long>,
    ): List<ItemKey> {
        val have = ids.mapNotNull { id -> all[id]?.takeIf { it > 0 }?.let { id to it } }.toMap()
        have.keys.chunked(CHUNK).forEach { chunk -> save(s, kind, embedding, have, chunk) }
        return have.keys.map { ItemKey(s.id, it) }
    }

    /** The vectors of the sets of [kind] of the items [ids] made and kept, each with the size [have] of its set. */
    private fun save(
        s: SourceStore,
        kind: SetKind,
        embedding: StoredEmbedding,
        have: Map<Long, Int>,
        ids: List<Long>,
    ) {
        val made = sets.members(s, kind, embedding.encoder, ids)
        ids.forEach { id ->
            embedding.embedding.of(made[id].orEmpty())?.let {
                s.setVectors.save(id, kind, embedding.id, have.getValue(id), it)
            }
        }
    }

    companion object {
        private const val CHUNK = 200

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        private const val PORTION = 1000

        /** The task of the queue making the works' sets' vectors. */
        private val KIND = KeyedKind.MAKE_SITE_ITEM_SET_VECTORS

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.SET_VECTOR_MAKING

        private fun task(type: String, scope: WorkScope) = Task(KIND, type = type, works = scope)
    }
}
