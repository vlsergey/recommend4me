package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.likeness.Likenesses
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.work.Works
import io.github.vlsergey.recommend4me.worklist.ListIndex
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.PredictionOrder
import io.github.vlsergey.recommend4me.worklist.StageDue
import io.github.vlsergey.recommend4me.worklist.StagePortions
import io.github.vlsergey.recommend4me.worklist.StageWork
import io.github.vlsergey.recommend4me.worklist.TakenPortion
import io.github.vlsergey.recommend4me.worklist.WorkStage
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(WorkPredictions::class.java)

/**
 * THE EXPECTED GRADE AND INTEREST OF THE WORKS — THE STAGE [WorkStage.WORK_PREDICTING] ([StagePortions]; owner,
 * 2026-11-19: "its work (writing the computed fields) leads to planning the task 'set the grade and the interest'";
 * docs/computations.md, 9 and 10): of the works whose data, answers, grades, items, fields, vectors, pictures or sets
 * changed since it did them — the fields done of them first —, of every work by a new model of the grades ([fitted]).
 * The oldest predictions first, with two more tasks descending from the highest previous grade and interest when a
 * model changes. Each scores a [PORTION] of works by the same models and features ([EveryWork.ofKeys]), the predictions
 * written where they changed ([Scoring.score]), every one marked done. Of no model of the grades, none scored. Planned
 * by what the expectations read ([PredictionTriggers]).
 *
 * THE AVERAGE WORK of a new model counted along its pass ([AverageCount]) — every work's features and vectors as they
 * are scored — kept at the end of the pass, for the next training ([AverageWorkRepository]); where it stands kept in
 * the model database ([ScoreSweepRepository]), never in the memory. A work done again in the pass, changed meanwhile,
 * is counted again.
 */
@Component
class WorkPredictions(
    private val stores: Stores,
    private val plugins: Plugins,
    private val everyWork: EveryWork,
    private val scoring: Scoring,
    private val kept: KeptModels,
    private val likenesses: Likenesses,
    private val tasks: Tasks,
    private val works: Works,
    private val lists: ListIndexes,
    private val portions: StagePortions,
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
        tasks.resumption.resumes(BY_GRADE) { left, reason ->
            left.work.type?.let { planByGrade(it, reason, left.anchor) }
        }
        tasks.resumption.resumes(BY_INTEREST) { left, reason ->
            left.work.type?.let { planByInterest(it, reason, left.anchor) }
        }
    }

    /**
     * A new model of the grades of the type: every work's expectation made anew — done before now, it is to be done
     * again —; the average work counted along anew.
     */
    @EventListener
    fun fitted(event: GradeModelFitEvent) {
        val type = stores.type(event.type) ?: return
        val reason = "trained"
        portions.require(STAGE, type.id, type.sources.map { it.id })
        type.sweep.save(SweepState(trainedAt(type), AverageWork.basis(plugins, type), Instant.now(), 0, 0, null))
        planByGrade(type.id, reason, null)
        planByInterest(type.id, reason, null)
        plan(type.id, reason)
    }

    /** The expectations of the works of the [typeId] planned, for the [reason]. */
    override fun plan(typeId: String, reason: String) =
        tasks.plan(
            Task(KIND, type = typeId),
            null,
            reason,
            priority = TaskPriority.BACKGROUND,
        ) {
            if (turn(typeId)) tasks.again("sweep")
        }

    private fun planByGrade(typeId: String, reason: String, anchor: String?) =
        tasks.plan(Task(BY_GRADE, type = typeId), null, reason, priority = TaskPriority.BACKGROUND, anchor = anchor) {
            ranked(typeId, PredictionOrder.GRADE)
        }

    private fun planByInterest(typeId: String, reason: String, anchor: String?) =
        tasks.plan(
            Task(BY_INTEREST, type = typeId),
            null,
            reason,
            priority = TaskPriority.BACKGROUND,
            anchor = anchor,
        ) {
            ranked(typeId, PredictionOrder.INTEREST)
        }

    private fun ranked(typeId: String, order: PredictionOrder) {
        val type = stores.contentType(typeId)
        val index = lists.of(typeId)
        val batch = order.next(index, type.sources.map { it.id }, PORTION, tasks.running?.anchor)
        if (batch.taken.works.isEmpty()) return
        val model = kept.load(type) ?: return
        scored(type, index, model, batch.taken)
        batch.next?.let { tasks.again("sweep", anchor = it) }
    }

    /**
     * ONE TURN: the next [portion] works of the [typeId] whose expectation is to be made, scored; whether more is left.
     * /
     */
    internal fun turn(typeId: String, portion: Int = PORTION): Boolean {
        val type = stores.contentType(typeId)
        val index = lists.of(typeId)
        // Of no model of the grades, no expectation to make
        val model = kept.load(type) ?: return false
        val taken = portions.next(STAGE, typeId, type.sources.map { it.id }, portion)
        // A ranked batch can finish the last pending works. Persist the chronological date even in that case.
        if (taken.works.isNotEmpty()) scored(type, index, model, taken) else index.commit()
        if (!taken.more) finish(type, index)
        return taken.more
    }

    /**
     * The [items] of the [type] scored by the [model], their predictions written where they changed, the average work
     * of the pass under way counted along; told.
     */
    private fun scored(
        type: TypeStore,
        index: ListIndex,
        model: TrainedModel,
        taken: TakenPortion,
    ) {
        val started = System.currentTimeMillis()
        val items = taken.works
        val basis = AverageWork.basis(plugins, type)
        val state =
            type.sweep.load()?.takeIf { it.model.toEpochMilli() == model.meta.trainedAtMillis && it.basis == basis }
        val count = state?.let { counted(type, it) }
        val interest = kept.loadInterest(type)
        val likeness = likenesses.asMade(type, ratingsOf(type).map { it.key })
        val clusters = works.ofKeys(type, items.map { it.key })
        val done = items.mapTo(HashSet()) { it.key }
        var scored = 0
        var changed = 0
        val named = items.map { clusters.representative(it.key) }.distinct()
        everyWork.ofKeys(type, likeness, named, model.meta.languages(), count, kept = true) { read ->
            val made = scoring.score(read.catalogue, model, interest)
            count?.addAll(read)
            scored += made.items
            changed += made.changed
            read.catalogue.items.forEach { done += clusters.members(it.key) }
        }
        portions.done(STAGE, type.id, taken, done)
        index.commit()
        if (state != null && count != null)
            type.sweep.save(
                SweepState(
                    state.model,
                    basis,
                    state.began,
                    state.scored + scored,
                    state.changed + changed,
                    count.pack(),
                )
            )
        log.info(
            "{}: the expectations of {} works made in {} ms, {} of {} predictions changed",
            type.id,
            items.size,
            System.currentTimeMillis() - started,
            changed,
            scored,
        )
    }

    /** The sums of the average work counted so far by the pass [state] of the [type]. */
    private fun counted(type: TypeStore, state: SweepState) =
        AverageCount(plugins.textEncoder(), plugins.imageEncoder(), type.setDirections.ids()).also { c ->
            state.counted?.let(c::resume)
        }

    /**
     * Every work expected: of a pass by a new model, the average work counted kept for the next training, the pass
     * forgotten. Nothing of no pass under way.
     */
    private fun finish(type: TypeStore, index: ListIndex) {
        val state = type.sweep.load() ?: return
        // The last ready work may precede the next field batch. Keep the sums until those works can be scored.
        if (StageDue.of(index, STAGE, type.sources.map { it.id }).hasOutstanding(index)) return
        if (state.counted != null) type.averageWork.save(counted(type, state).made(), state.basis)
        type.sweep.forget()
        log.info(
            "{}: every work expected in {} s since the pass began: {} predictions made, {} of them changed",
            type.id,
            Duration.between(state.began, Instant.now()).toSeconds(),
            state.scored,
            state.changed,
        )
    }

    companion object {
        /** The task of the queue making the works' expectations. */
        private val KIND = KeyedKind.PREDICT_WORKS
        private val BY_GRADE = KeyedKind.PREDICT_WORKS_BY_GRADE
        private val BY_INTEREST = KeyedKind.PREDICT_WORKS_BY_INTEREST

        /** The works a turn takes (owner, 2026-11-19: "each of the tasks does at most N operations, say, 1000"). */
        const val PORTION = 1000

        /** The stage of the tasks over the works it is. */
        private val STAGE = WorkStage.WORK_PREDICTING

        /** When the model of the grades of the [type] kept was trained; the beginning of time of none. */
        private fun trainedAt(type: TypeStore): Instant = type.models.trainedAt() ?: Instant.EPOCH
    }
}
