package io.github.vlsergey.recommend4me.progress

import java.time.Duration
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import org.slf4j.Logger

/**
 * THE PROGRESS OF A LONG WORK, TOLD IN THE LOG (owner, 2026-12-01: "any code that may run long writes its progress and
 * the expected time of its end to the log once a minute"): [what] it is, how much of its [total] is done, how long it
 * has taken, and when it is expected to end at the pace it has gone so far — told once an [every] at most, as it
 * advances, and once as it ends ([ended]).
 */
class LoggedProgress(
    private val log: Logger,
    private val what: String,
    private val total: Long,
    private val every: Duration = Duration.ofMinutes(1),
) {
    private val started = System.nanoTime()
    private var told = started
    private var done = 0L

    /** [by] more done: told in the log when an [every] has passed since it last was. */
    fun advance(by: Long = 1) {
        done += by
        val now = System.nanoTime()
        if (now - told >= every.toNanos()) {
            told = now
            tell(now)
        }
    }

    /** The end of the work, told. */
    fun ended() =
        log.info("{}: {} of {} done in {}", what, done, total, Duration.ofNanos(System.nanoTime() - started).short())

    private fun tell(now: Long) {
        val spent = Duration.ofNanos(now - started)
        val left = if (done == 0L) null else spent.multipliedBy((total - done).coerceAtLeast(0)).dividedBy(done)
        log.info(
            "{}: {} of {} done ({} %) in {}, {}",
            what,
            done,
            total,
            if (total > 0) done * PERCENT / total else 0,
            spent.short(),
            left?.let { "to end in ${it.short()}, at ${LocalTime.now().plus(it).truncatedTo(ChronoUnit.MINUTES)}" }
                ?: "the end not known yet",
        )
    }

    private fun Duration.short(): String = "%d:%02d:%02d".format(toHours(), toMinutesPart(), toSecondsPart())

    private companion object {
        const val PERCENT = 100
    }
}
