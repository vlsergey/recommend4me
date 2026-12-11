package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.card.ApplicationEnd
import io.github.vlsergey.recommend4me.launcher.NotForTests
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.TaskCursor
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(StageRun::class.java)

/**
 * A RUN OF SOME STAGES ALONE (owner, 2026-12-11: "scripts that go through some stages whole, as fast as can be, the
 * application off"): the application started with `recommend4me.stage-run` naming stages ([WorkStage], in the order
 * asked) does each of them of every work of every type and scope, one stage after another, and ends. Each is done by
 * its owner's own work of the queue ([StageWork]) — every work marked done and dated in the index of the list as the
 * queue's stage does it, its sweeps complete — and the queue admits its kind alone meanwhile ([Tasks.admitted]): no
 * other computation takes a turn between its portions. What the start resumes and what the stage plans of the stages
 * after it stay in the queue, for the next start of the application. The time of every stage told in the log, its
 * progress as its sweeps tell theirs.
 *
 * The run ends the process when its last stage is done: it is what no test can run ([NotForTests]).
 */
@Component
@NotForTests
class StageRun(
    @Value("\${recommend4me.stage-run:}") asked: List<String>,
    works: List<StageWork>,
    private val stores: Stores,
    private val tasks: Tasks,
    private val background: Background,
    private val end: ApplicationEnd,
) {
    /** The owner of every stage: one of each. */
    private val owners = works.associateBy { it.stage }

    /** The stages asked, in their order. */
    private val stages = asked.filter { it.isNotBlank() }.map { owners.getValue(WorkStage.valueOf(it.trim())) }

    init {
        check(owners.size == works.size && owners.keys == WorkStage.entries.toSet()) {
            "Not one owner of every stage: ${works.map { it.stage }}"
        }
        check(works.map { it.kind }.toSet().size == works.size) { "Not a kind of work of every stage its own" }
        // Nothing begins before the first stage's turn: neither what the start resumes nor what it plans
        if (stages.isNotEmpty()) tasks.admitted = emptySet()
    }

    @EventListener(ApplicationReadyEvent::class)
    fun ready() {
        if (stages.isNotEmpty()) background.start("stage-run") { run() }
    }

    /** Every stage asked done, one after another; the application ended then — not of a stop under way. */
    private fun run() {
        if (tasks.paused) {
            log.error("The background works are paused by the user: no stage is run; let them go on first")
            end.endWith(FAILED)
            return
        }
        val started = System.currentTimeMillis()
        log.info("A run of the stages {} alone", stages.map { it.stage })
        for (owner in stages) {
            if (!done(owner)) return
        }
        log.info("The stages {} done in {}", stages.map { it.stage }, since(started))
        end.endWith(0)
    }

    /**
     * The stage of the [owner] done of every work: its kind alone admitted, its works of every type and scope planned
     * from their first work, waited for till none is due. Whether it ended so — not of the application stopping.
     */
    private fun done(owner: StageWork): Boolean {
        val started = System.currentTimeMillis()
        val works =
            stores.types.flatMap { type ->
                WorkScope.entries.map { scope -> Task(owner.kind, type = type.id, works = scope) }
            }
        tasks.admitted = setOf(owner.kind)
        works.forEach { owner.plan(it.type!!, it.works!!, REASON, TaskCursor.FIRST) }
        while (works.any { tasks.due(it) }) {
            if (tasks.stopping) return false
            Thread.sleep(LOOK.toMillis())
        }
        log.info("The stage {} done of every work in {}", owner.stage, since(started))
        return true
    }

    private companion object {
        /** The reason the stages are planned for: the user asked for them. */
        const val REASON = "asked"

        /** How often the run looks whether the works of its stage are done. */
        val LOOK: Duration = Duration.ofSeconds(2)

        /** The code the process ends with when no stage could run. */
        const val FAILED = 1

        /** The time since [started], milliseconds, as the log tells it: hours, minutes, seconds. */
        fun since(started: Long): String =
            Duration.ofMillis(System.currentTimeMillis() - started).let {
                "%d:%02d:%02d".format(it.toHours(), it.toMinutesPart(), it.toSecondsPart())
            }
    }
}
