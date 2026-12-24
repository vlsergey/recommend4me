package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.KeptModels
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.FieldModelFitEvent
import io.github.vlsergey.recommend4me.suggestion.WorkModelValues
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.Works
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(WorkFields::class.java)

/**
 * Every change the fields read of the works of the [type] done ([WorkStage.WORK_FIELD_FILLING]): the stages reading
 * them, or waiting for them, look again.
 */
data class WorkFieldFillEvent(val type: String)

/**
 * The fields of every marked and rated work of the [type] computed by the models as they are now: the models of the
 * grades made of them next (docs/computations.md, 1: the third stage).
 */
data class RatedWorkValueFillEvent(val type: String)

/**
 * Leave a pending change to the list writer, which tells other stages what changed. When the dates already agree, the
 * item can be processed even if the acknowledgement is outstanding. Acknowledged rows can still have old millisecond
 * dates or lack a date added later. Bring those dates up to date with the fields and preserve the other stages'
 * results.
 */
internal fun ListRow.withModelFields(kept: KeptRow?, awaitingListing: Set<Long>, at: Instant): ListRow? =
    if (kept == null || (key.id in awaitingListing && datedOtherThan(kept))) null
    else over(kept).dated(WorkDatum.MODEL_FIELD_VALUES, at)

/**
 * THE FIELDS THE MODELS COMPUTE, WRITTEN INTO THE INDEX OF THE LIST — THE STAGE [WorkStage.WORK_FIELD_FILLING]
 * ([StagePortions]; owner, 2026-11-19: "the listener of the event of a change of the fields' models creates the task of
 * computing the fields"; docs/computations.md, 9 and 10): of the works whose data, answers, vectors, pictures, sets or
 * cast changed since it did them — the stages making them done of them first —, of every work of a source whose fields'
 * models were fitted anew ([fitted]); one background task of a type, the marked and rated works not told apart from the
 * others (owner, 2026-12-15), a [PORTION] of them a turn ([turn]) — those it did longest ago first —: the values the
 * models give each made now ([WorkModelValues]), the documents of those other than kept made anew and dated so, every
 * one marked done. The last of the marked and rated done, the models of the grades are made of them
 * ([RatedWorkValueFillEvent]).
 */
@Component
class WorkFields(
    private val stores: Stores,
    private val works: Works,
    private val tasks: Tasks,
    private val indexes: ListIndexes,
    private val modelValues: WorkModelValues,
    private val portions: StagePortions,
    private val events: ApplicationEventPublisher,
    private val kept: KeptModels,
) : StageWork {
    override val stage
        get() = STAGE

    override val kind
        get() = KIND

    // What the last run of the application left undone of it: planned again by the queue at its start, from where it
    // was to go on
    init {
        tasks.resumption.resumes(KIND) { left, reason ->
            val type = left.work.type ?: return@resumes
            plan(type, reason)
        }
    }

    /** The models of a source's fields fitted anew: every work of it is to be done again. */
    @EventListener
    fun fitted(event: FieldModelFitEvent) {
        val type = stores.typeOf(event.source)
        portions.require(STAGE, type.id, listOf(event.source))
        plan(type.id, "chances")
    }

    /** A write can also release a deferred field update, even if the write itself only changed a grade. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages || deferred(event)) plan(event.type, "items")
    }

    private fun deferred(event: WorkDocumentWriteEvent): Boolean {
        val type = requireNotNull(stores.type(event.type))
        val sources = sourcesOf(type).intersect(event.items.map { it.source }.toSet())
        if (sources.isEmpty()) return false
        val index = indexes.of(event.type)
        return NextWorks.anyAmong(index, StageDue.of(index, STAGE, sources), event.items)
    }

    private fun sourcesOf(type: TypeStore) = type.sources.filter { s -> s.schema.facets.any { it.infer } }.map { it.id }

    /** The fields of the works of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, reason: String) =
        tasks.plan(
            Task(KIND, type = typeId),
            null,
            reason,
            priority = TaskPriority.BACKGROUND,
        ) {
            if (turn(typeId)) tasks.again("sweep")
        }

    /**
     * ONE TURN: the next [portion] works of the [typeId] whose fields are to be computed, done; whether more is left. /
     */
    internal fun turn(typeId: String, portion: Int = PORTION): Boolean {
        val type = stores.type(typeId) ?: return false
        val sources = sourcesOf(type)
        val taken = portions.next(STAGE, typeId, sources, portion)
        var waiting = 0
        if (taken.works.isNotEmpty()) {
            val index = indexes.of(typeId)
            val marked = markedAmong(index, taken.keys).isNotEmpty()
            waiting = filled(type, index, taken)
            if (!taken.more && waiting == 0) events.publishEvent(WorkFieldFillEvent(typeId))
            // The last of the marked and rated done: the models of the grades made of them
            if (marked && !portions.anyMarkedDue(STAGE, typeId, sources))
                events.publishEvent(RatedWorkValueFillEvent(typeId))
        }
        // A blocked portion would take exactly the same keys again. The document write wakes it instead.
        return taken.more && waiting < taken.works.size
    }

    /** Compute the fields of the works [taken] and write changes. How many still await the list writer. */
    private fun filled(type: TypeStore, index: ListIndex, taken: TakenPortion): Int {
        val started = System.currentTimeMillis()
        val items = taken.works
        val clusters = works.ofKeys(type, items.map { it.key })
        // Where the model of interest places the neutral, read once for the portion
        val neutral = kept.neutral(type)
        val written =
            items.groupBy({ it.key.source }, { it.key.id }).mapNotNull { (source, ids) ->
                val s = type.source(source) ?: return@mapNotNull null
                val known = EveryItemFacets(s.items.facetsOf(ids), s.corrections.facetsOf(ids))
                val fresh = modelValues.of(s, ids, known)
                index.written { write(s, index, taken.at, clusters, fresh, ids, neutral) }
            }
        val changed = written.sumOf { it.changed }
        // A work whose document waits for the writing of the index stays due: done again once it is written anew
        val waiting = written.flatMap { it.waiting }.toSet()
        portions.done(STAGE, type.id, taken, taken.keys.filter { it !in waiting })
        index.commit()
        log.info(
            "{}: the fields of {} works computed in {} ms, {} rewritten, {} awaiting listing",
            type.id,
            items.size - waiting.size,
            System.currentTimeMillis() - started,
            changed,
            waiting.size,
        )
        return waiting.size
    }

    /**
     * Of the items [ids] of the source [s], the documents of those whose values [fresh] are not those the [index] keeps
     * made anew, with their stages and dates as written, what the models gave them dated by when the portion was taken
     * [at]. A document still awaiting the list writer stays due. How many changed, and the works left so.
     */
    private fun write(
        s: SourceStore,
        index: ListIndex,
        at: Instant,
        clusters: WorkClusters,
        fresh: Map<Long, Map<String, List<ValueKey>>>,
        ids: List<Long>,
        neutral: Double?,
    ): Written {
        val kept = index.written { ListModelValues.of(it, s, ids) }
        val other = ids.filter { id -> asSets(fresh[id]) != asSets(kept[id]) }
        if (other.isEmpty()) return Written(0, emptyList())
        val (predicted, written) =
            index.written { ListPredictions.of(it, s.id, other) to ListKeptRows.of(it, s.id, other) }
        val awaitingListing = HashSet<Long>()
        val rows = ListRows.read(s, other, clusters, fresh, predicted, neutral, awaitingListing)
        val waiting = ArrayList<ItemKey>()
        val ready = rows.mapNotNull { r ->
            r.withModelFields(written[r.key.id], awaitingListing, at).also { if (it == null) waiting += r.key }
        }
        index.replace(ready)
        return Written(ready.size, waiting)
    }

    /** Of the works of one source, how many came out other than kept, and those whose documents wait to be written. */
    private class Written(val changed: Int, val waiting: List<ItemKey>)

    companion object {
        /** The task of the queue computing the works' fields. */
        private val KIND = KeyedKind.FILL_WORK_FIELDS

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.WORK_FIELD_FILLING

        /** The values of every facet as sets: their order is no change. */
        private fun asSets(values: Map<String, List<ValueKey>>?): Map<String, Set<ValueKey>> =
            values.orEmpty().mapValues { it.value.toSet() }.filterValues { it.isNotEmpty() }
    }
}
