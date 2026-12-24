package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.springframework.context.ApplicationEventPublisher

/**
 * The first and last previous work_field_filling_done in the ordered portion (null if never done), and the new value
 * written to that column, to DuckDB's microsecond.
 */
data class FieldBatch(val first: Instant?, val last: Instant?, val asOf: Instant)

/** A committed portion. Only this event says whether the stage has run out of work. */
data class WorkFieldFillEvent(val batch: FieldBatch, val queueEmpty: Boolean)

/** Model fields written for a work with at least one answered field. */
data class AnsweredWorkFieldFillEvent(val batch: FieldBatch)

/** Model fields written for a work with an explicit interest mark of any level. */
data class InterestMarkedWorkFieldFillEvent(val batch: FieldBatch)

/** Model fields written for a work with a current grade. */
data class RatedWorkFieldFillEvent(val batch: FieldBatch)

/** These listeners run synchronously in the field task. The task already supplies the content type. */
internal fun Tasks.fieldType(): String {
    val task = checkNotNull(running).work
    check(task.kind == KeyedKind.FILL_WORK_FIELDS)
    return checkNotNull(task.type)
}

/** Overlapping categories of documents actually rewritten. The stage also dates unchanged results. */
internal class WorkFieldFills {
    private var answered = false
    private var interest = false
    private var rated = false

    fun written(values: RowValues) {
        answered = answered || values.fieldsSet
        interest = interest || values.interestMarked
        rated = rated || values.graded
    }

    /** No listener can observe an uncommitted portion. A fully deferred portion has no result to report. */
    fun commit(index: ListIndex, events: ApplicationEventPublisher, taken: TakenPortion, waiting: Int) {
        index.commit()
        if (waiting == taken.works.size) return
        val batch =
            FieldBatch(taken.works.first().done, taken.works.last().done, taken.at.truncatedTo(ChronoUnit.MICROS))
        if (answered) events.publishEvent(AnsweredWorkFieldFillEvent(batch))
        if (interest) events.publishEvent(InterestMarkedWorkFieldFillEvent(batch))
        if (rated) events.publishEvent(RatedWorkFieldFillEvent(batch))
        events.publishEvent(WorkFieldFillEvent(batch, queueEmpty = !taken.more && waiting == 0))
    }
}
