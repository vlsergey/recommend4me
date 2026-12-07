package io.github.vlsergey.recommend4me.progress

import java.time.Duration
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import org.slf4j.Logger

/**
 * THE PROGRESS OF A LONG WORK, TOLD IN THE LOG (owner, 2026-12-01: "any code that may run long writes its progress and
 * the expected time of its end to the log once a minute"): [what] it is, how much of its [total] is done, how long it
 * has taken, and when it is expected to end at the pace it has gone so far — told once an [every] at most, as it
 * advances, and once as it ends ([ended]). A total known or estimated as the work begins — a count it has, an estimate
 * of a store —; one it learns as it goes given anew ([totalKnown]); one counted only as the work goes past its first
 * step, of a work mostly done in one ([left]); of none known, nought, no end foretold.
 *
 * In the plugins' API: a plugin's long work tells its progress alike — a migration of a source's file, a search.
 */
class LoggedProgress(
    private val log: Logger,
    private val what: String,
    private var total: Long,
    private val every: Duration = Duration.ofMinutes(1),
) {
    /**
     * Of a work done again and again, mostly in one step — a sweep of a stage, a portion of works a turn —, whose total
     * is a count of its own: what is [left] of it counted only as it goes past its first step, or as its progress is
     * first told, the total what was done till then and that. A work of one step counts nothing (2026-12-07: the counts
     * of the sweeps took a sixth of the tests' time).
     */
    constructor(log: Logger, what: String, left: () -> Long) : this(log, what, 0L) {
        this.left = left
    }

    private var left: (() -> Long)? = null
    private val started = System.nanoTime()
    private var told = started
    private var done = 0L

    /** [by] more done: told in the log when an [every] has passed since it last was. */
    fun advance(by: Long = 1) {
        if (done > 0) counted()
        done += by
        val now = System.nanoTime()
        if (now - told >= every.toNanos()) {
            told = now
            tell(now)
        }
    }

    /** The total as the work knows it now: of a work that learns it as it goes, a site's job saying it page by page. */
    fun totalKnown(total: Long) {
        this.total = total
    }

    /** The end of the work, told — of a work of nothing to do that did nothing, nothing: "0 of 0" says nothing. */
    fun ended() {
        if (done == 0L && total <= 0L) return
        log.info("{}: {} of {} done in {}", what, done, total, Duration.ofNanos(System.nanoTime() - started).short())
    }

    /**
     * The end of the work told if it ran long enough to tell its progress before: of a work done again and again,
     * mostly in moments — the writing of the index of the list, a sweep of a stage —, whose every run logs its own
     * line.
     */
    fun endedIfLong() {
        if (told != started) ended()
    }

    /** What is [left] counted, once: the total what was done and that. */
    private fun counted() {
        left?.let { total = done + it() }
        left = null
    }

    private fun tell(now: Long) {
        counted()
        val spent = Duration.ofNanos(now - started)
        if (total <= 0) {
            log.info("{}: {} done in {}, the total not known", what, done, spent.short())
            return
        }
        val left = if (done == 0L) null else spent.multipliedBy((total - done).coerceAtLeast(0)).dividedBy(done)
        log.info(
            "{}: {} of {} done ({} %) in {}, {}",
            what,
            done,
            total,
            done * PERCENT / total,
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
