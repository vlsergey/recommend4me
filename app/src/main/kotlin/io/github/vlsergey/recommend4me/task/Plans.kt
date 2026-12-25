package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.background.Later
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(Plans::class.java)

/** A continuation must never overwrite the starting point of a newer request. */
internal class Position(val anchor: String?, val continuation: Boolean = false)

/**
 * THE WORKS PLANNED, of the [Tasks]: each with when it is due, since when it is planned, why, its priority, where it
 * goes on from, and what it does — begun here when it is due, among the works waiting their turn ([Turns]). Planned
 * again before it is due, a work is planned once: its reasons summed, its due time the newer, what it does the newer;
 * planned while a work alike waits its turn, not begun, it is that one — it reads the data as they are when it begins.
 * Of every work begun, the thread that waits its turn and runs it is the [background]'s, for the time of the work.
 * Every plan kept in the [records] from its planning to its end, by its number: a plan of a work running made anew is
 * another.
 */
internal class Plans(private val turns: Turns, private val background: Background, private val records: TaskRecords) {
    /** The number of the next plan. */
    private val nextNo = AtomicLong(records.firstPlan)

    /** The works planned, by the work; guarded by itself. */
    private val planned = HashMap<Task<*>, Plan>()

    /**
     * A work planned, of the number [no]: [task] — what it does, given the place it waits its turn in — once [due];
     * [timer] its begin.
     */
    class Plan(
        val no: Long,
        val work: Task<*>,
        val due: Instant,
        val since: Instant,
        val reasons: Map<String, Int>,
        val priority: TaskPriority,
        val anchor: String?,
        val task: (Waiter, Instant) -> Unit,
    ) {
        @Volatile var timer: Later? = null

        fun details() = PlannedTask(work, due, since, reasons, priority, anchor)
    }

    /**
     * The [work] planned for [due] — when null, as planned before, else at once — for the [reasons], of the [priority]
     * (the higher of it and the one planned before); it does [task] when its turn comes, given since when it is
     * planned.
     */
    fun plan(
        work: Task<*>,
        due: Instant?,
        reasons: Map<String, Int>,
        priority: TaskPriority,
        position: Position,
        task: (Waiter, Instant) -> Unit,
    ) {
        synchronized(planned) {
            if (position.continuation && work in planned) return
            if (
                turns.joined(work, reasons, priority) { waiting ->
                    if (!position.continuation && waiting.anchor != position.anchor) {
                        records.reanchor(work, position.anchor)
                        waiting.anchor = position.anchor
                    }
                }
            )
                return
            val old = planned.remove(work)
            old?.timer?.cancel()
            val now = Instant.now()
            val plan =
                Plan(
                    old?.no ?: nextNo.getAndIncrement(),
                    work,
                    due ?: old?.due ?: now,
                    old?.since ?: now,
                    Turns.merged(old?.reasons.orEmpty(), reasons),
                    old?.priority?.let { minOf(it, priority) } ?: priority,
                    position.anchor,
                    task,
                )
            planned[work] = plan
            records.planned(plan.no, plan.details())
            val delay = Duration.between(now, plan.due).toMillis().coerceAtLeast(0)
            plan.timer = background.later("tasks: $work", Duration.ofMillis(delay)) { begin(plan) }
        }
    }

    /** The [work] begins now, of its caller: no longer planned; its plan, none if it was not planned. */
    fun take(work: Task<*>): Plan? = synchronized(planned) { planned.remove(work) }?.also { it.timer?.cancel() }

    /** The [plan] ended — done, failed or given up for newer data — but not by the stop: its record goes. */
    fun ended(plan: Plan) {
        if (!turns.closed) records.ended(plan.work, plan.no)
    }

    /** Whether the [work] is planned. */
    fun has(work: Task<*>): Boolean = synchronized(planned) { work in planned }

    /** The works planned, the soonest due first. */
    fun list(): List<PlannedTask> =
        synchronized(planned) { planned.values.toList() }.sortedBy { it.due }.map { it.details() }

    /**
     * The works paused by the user let go on, or other kinds admitted ([Turns.admitted]): every plan begun anew when it
     * is due — those that came due meanwhile at once, in the order they were due.
     */
    fun resume() =
        synchronized(planned) {
            val now = Instant.now()
            planned.values
                .sortedBy { it.due }
                .forEach { plan ->
                    plan.timer?.cancel()
                    val delay = Duration.between(now, plan.due).toMillis().coerceAtLeast(0)
                    plan.timer = background.later("tasks: ${plan.work}", Duration.ofMillis(delay)) { begin(plan) }
                }
        }

    /**
     * The [plan] due, on the thread the background begun it on: put among the works waiting their turn — or joined to a
     * work alike waiting — and run once its turn comes. Nothing of a plan planned again or taken meanwhile. Gone from
     * the plans and among the waiting at once: never told neither planned nor waiting between. While the works are
     * paused by the user, or the queue admits no work of its kind ([Turns.admitted]), it stays planned, past due, and
     * is begun as they go on or it is admitted ([resume]).
     */
    private fun begin(plan: Plan) {
        val (entry, own) =
            synchronized(planned) {
                if (planned[plan.work] !== plan || turns.paused || !turns.admits(plan.work)) return
                planned.remove(plan.work)
                turns.enter(plan.work, plan.reasons, joinAlike = true, plan.priority, plan.anchor)
            }
        if (own) run(plan, entry)
    }

    /**
     * The [plan] run as the work [entry]. A BOUNDARY of the background: the work runs whatever code its owner gave — a
     * plugin's among it —, and its failure is told here, where nobody else would hear of it.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(plan: Plan, entry: Waiter) {
        try {
            plan.task(entry, plan.since)
        } catch (e: CancellationException) {
            log.info("{} given up for newer data, done again after them: {}", plan.work, e.message)
        } catch (e: Exception) {
            if (turns.closed)
                log.info("{} stopped with the application, done at the next start: {}", plan.work, e.message)
            else log.warn("{} failed: {}", plan.work, e.message, e)
        } finally {
            ended(plan)
        }
    }
}
