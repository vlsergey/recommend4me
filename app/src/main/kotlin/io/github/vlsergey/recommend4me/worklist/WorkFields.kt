package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.cast.WorkCastNameFillEvent
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.model.KeptModels
import io.github.vlsergey.recommend4me.setvector.WorkSetVectorFillEvent
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.FieldModelFitEvent
import io.github.vlsergey.recommend4me.suggestion.WorkModelValues
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.textvector.WorkTextVectorFillEvent
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.Works
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(WorkFields::class.java)

/**
 * Every change the fields read of the works of the [scope] of the [type] done ([WorkStage.WORK_FIELD_FILLING]): the
 * stages reading them, or waiting for them, look again.
 */
data class WorkFieldFillEvent(val type: String, val scope: WorkScope)

/**
 * The fields of every marked and rated work of the [type] computed by the models as they are now: the models of the
 * grades made of them next (docs/computations.md, 1: the third stage).
 */
data class RatedWorkValueFillEvent(val type: String)

/**
 * THE FIELDS THE MODELS COMPUTE, WRITTEN INTO THE INDEX OF THE LIST — THE STAGE [WorkStage.WORK_FIELD_FILLING]
 * ([StagePortions]; owner, 2026-11-19: "the listener of the event of a change of the fields' models creates the task of
 * computing the fields… in two copies: for the marked and/or rated works and for the other works";
 * docs/computations.md, 9 and 10): of the works whose data, answers, vectors, pictures, sets or cast changed since it
 * did them — the stages making them done of them first —, of every work of a source whose fields' models were fitted
 * anew ([fitted]); a task of the marked and rated works, and one of the others after every other task, a [PORTION] of
 * them a turn ([turn]) — those it did longest ago first —: the values the models give each made now
 * ([WorkModelValues]), the documents of those other than kept made anew and dated so, every one marked done. The marked
 * and rated all done, the models of the grades are made of them ([RatedWorkValueFillEvent]).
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
            val scope = left.work.works ?: return@resumes
            plan(type, scope, reason)
        }
    }

    /**
     * The models of a source's fields fitted anew: every work of it is to be done again, the marked and rated and the
     * others from the first.
     */
    @EventListener
    fun fitted(event: FieldModelFitEvent) {
        val type = stores.typeOf(event.source)
        portions.require(STAGE, type.id, listOf(event.source))
        WorkScope.entries.forEach { plan(type.id, it, "chances") }
    }

    /** The documents of works written anew, of what the fields are made of changed: their fields computed. */
    @EventListener
    fun documentsWritten(event: WorkDocumentWriteEvent) {
        if (STAGE in event.stages)
            WorkScope.entries.forEach {
                plan(event.type, it, "items")
            }
    }

    /** The vectors of the texts the fields wait for done: the fields of the works they got past computed. */
    @EventListener fun vectorsFilled(event: WorkTextVectorFillEvent) = plan(event.type, event.scope, "texts")

    /** The names of the casts the fields wait for done: the fields of the works they got past computed. */
    @EventListener fun castNamesFilled(event: WorkCastNameFillEvent) = plan(event.type, event.scope, "castNames")

    /** The sets the fields wait for done: the fields of the works they got past computed. */
    @EventListener fun setsFilled(event: WorkSetVectorFillEvent) = plan(event.type, event.scope, "setVectors")

    /** The fields of the works of the [scope] of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, scope: WorkScope, reason: String) =
        tasks.plan(
            Task(KIND, type = typeId, works = scope),
            null,
            reason,
            priority = NextWorks.priority(scope),
        ) {
            if (turn(typeId, scope)) tasks.again("sweep")
        }

    /**
     * ONE TURN: the next [portion] works of the [scope] of the [typeId] whose fields are to be computed, done; whether
     * more is left. /
     */
    internal fun turn(typeId: String, scope: WorkScope, portion: Int = PORTION): Boolean {
        val type = stores.type(typeId) ?: return false
        // Of the sources whose models work out a field
        val sources = type.sources.filter { s -> s.schema.facets.any { it.infer } }.map { it.id }
        val taken = portions.next(STAGE, typeId, sources, scope, portion)
        if (taken.works.isNotEmpty()) {
            filled(type, indexes.of(typeId), scope, taken)
            // The marked and rated all done: the models of the grades made of them
            if (!taken.more) {
                events.publishEvent(WorkFieldFillEvent(typeId, scope))
                if (scope == WorkScope.MARKED) events.publishEvent(RatedWorkValueFillEvent(typeId))
            }
        }
        return taken.more
    }

    /** The fields of the works [taken] of the [scope] of the [type] computed, written where they changed, told. */
    private fun filled(type: TypeStore, index: ListIndex, scope: WorkScope, taken: TakenPortion) {
        val started = System.currentTimeMillis()
        val items = taken.works
        val clusters = works.ofKeys(type, items.map { it.key })
        // Where the model of interest places the neutral, read once for the portion
        val neutral = kept.loadInterest(type)?.meta?.neutral()
        val changed =
            items.groupBy({ it.key.source }, { it.key.id }).entries.sumOf { (source, ids) ->
                val s = type.source(source) ?: return@sumOf 0
                val known = EveryItemFacets(s.items.facetsOf(ids), s.corrections.facetsOf(ids))
                write(s, index, taken.at, clusters, modelValues.of(s, ids, known), ids, neutral)
            }
        portions.done(STAGE, type.id, taken, taken.keys)
        index.commit()
        log.info(
            "{}: the fields of {} {} works computed in {} ms, {} of them other than kept",
            type.id,
            items.size,
            scope.value,
            System.currentTimeMillis() - started,
            changed,
        )
    }

    /**
     * Of the items [ids] of the source [s], the documents of those whose values [fresh] are not those the [index] keeps
     * made anew, with their stages and dates as written, what the models gave them dated by when the portion was taken
     * [at]: the expectation and whatever reads the fields see them — but of a document whose data the databases date
     * otherwise than it was written: the writing of the index makes it anew, telling the stages reading that data, and
     * this stage does it again after it. How many.
     */
    private fun write(
        s: SourceStore,
        index: ListIndex,
        at: Long,
        clusters: WorkClusters,
        fresh: Map<Long, Map<String, List<ValueKey>>>,
        ids: List<Long>,
        neutral: Double?,
    ): Int {
        val kept = index.written { ListModelValues.of(it, s, ids) }
        val other = ids.filter { id -> asSets(fresh[id]) != asSets(kept[id]) }
        if (other.isNotEmpty()) {
            val (predicted, written) =
                index.written { ListPredictions.of(it, s.id, other) to ListKeptRows.of(it, s.id, other) }
            index.replace(
                ListRows.read(s, other, clusters, fresh, predicted, neutral).mapNotNull { r ->
                    // A document whose data changed since it was written is the writing's of the index, which tells
                    // the stages reading that data: written here, its change was in it and told to none
                    val kept = written[r.key.id]?.takeIf { !r.datedOtherThan(it) } ?: return@mapNotNull null
                    r.over(kept).dated(WorkDatum.MODEL_FIELD_VALUES, at)
                }
            )
        }
        return other.size
    }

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
