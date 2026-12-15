package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import java.time.Instant

/**
 * A work the last run of the application left undone: planned, waiting its turn or running; why, and of what priority.
 */
data class LeftTask(val work: Task<*>, val reasons: Map<String, Int>, val priority: TaskPriority)

/**
 * The row the queue keeps of a kind of work and of what it is of: the content type it is of ([type], a source's work of
 * the type of its source), when its next run is anchored ([nextAnchor]: since when it is planned), its last run, and
 * how long its last runs not given up took ([durations], in milliseconds, the last first).
 */
class KeptTask(
    val work: Task<*>,
    val type: String?,
    val nextAnchor: Instant?,
    val last: FinishedTask?,
    val durations: List<Long>,
)

/**
 * WHERE THE QUEUE OF THE [Tasks] IS KEPT: one row of every kind of work and of what it is of — common, of a content
 * type, of a source — its status, its plan, its last run and how long its last runs took (owner, 2026-12-15: "one table
 * describing the task: not a queue of tasks with arguments, but a queue of the possible kinds of tasks"), so a stop or
 * a crash leaves the works undone to the next start, and what a work takes outlives the process. What runs, its code
 * and its timer, is the process's own: a work of the last run is planned again by its owner ([left]).
 */
interface TaskRecords {
    /** The first plan's number of this run of the application: those of the runs before are below. */
    val firstPlan: Long

    /** The [work] planned, its plan [planNo], for [due], since [since], for the [reasons], of the [priority]. */
    fun planned(
        work: Task<*>,
        planNo: Long,
        due: Instant,
        since: Instant,
        reasons: Map<String, Int>,
        priority: TaskPriority,
    )

    /** The [work] begun: running. */
    fun began(work: Task<*>)

    /** A run of a work ended — done, failed or given up —, kept as its last, its time among the last ones. */
    fun ran(run: FinishedTask)

    /** The [work] of the plan [planNo] ended — done, failed or given up: done, unless a newer plan came meanwhile. */
    fun ended(work: Task<*>, planNo: Long)

    /** The works of the kind [what] the last run of the application left undone: taken, kept no more. */
    fun left(what: TaskKind): List<LeftTask>

    /** Every row kept, of the kinds still done. */
    fun rows(): List<KeptTask>

    /** The last runs, the oldest first. */
    fun runs(): List<FinishedTask>

    /** The last run of the [work]; none of a work never run. */
    fun lastRun(work: Task<*>): FinishedTask?

    /** Whether the user paused the background works: kept, so a start leaves them paused. */
    var paused: Boolean
}
