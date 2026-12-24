package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Tasks
import org.springframework.context.ApplicationEventPublisher

/** A committed portion. Only this event says whether the stage has run out of work. */
data class WorkFieldFillEvent(val queueEmpty: Boolean)

/** Model fields written for a work with at least one answered field. */
object AnsweredWorkFieldFillEvent

/** Model fields written for a work with an explicit interest mark of any level. */
object InterestMarkedWorkFieldFillEvent

/** Model fields written for a work with a current grade. */
object RatedWorkFieldFillEvent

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
        if (answered) events.publishEvent(AnsweredWorkFieldFillEvent)
        if (interest) events.publishEvent(InterestMarkedWorkFieldFillEvent)
        if (rated) events.publishEvent(RatedWorkFieldFillEvent)
        events.publishEvent(WorkFieldFillEvent(queueEmpty = !taken.more && waiting == 0))
    }
}
