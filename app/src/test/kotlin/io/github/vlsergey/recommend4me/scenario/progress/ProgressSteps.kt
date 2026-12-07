package io.github.vlsergey.recommend4me.scenario.progress

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.time.Duration
import kotlin.test.assertTrue
import org.slf4j.LoggerFactory

/**
 * A long work's progress ([LoggedProgress]) as the log tells it: the work's lines read as they are written, of a work
 * telling it every moment.
 */
class ProgressSteps {
    private val logger = LoggerFactory.getLogger(ProgressSteps::class.java) as Logger
    private val told =
        ListAppender<ILoggingEvent>().also {
            it.start()
            logger.addAppender(it)
        }

    @After
    fun detached() {
        logger.detachAppender(told)
    }

    /**
     * A work of the things given — a number, or "a total not known" — telling its progress every moment, a row a turn
     * of it: how many things more are done, whether the work ends then, and the line the log tells last, "…" standing
     * for a time.
     */
    @When("^a work of (\\d+ things|a total not known), telling its progress every moment, goes:$")
    fun goes(total: String, rows: DataTable) {
        val work = LoggedProgress(logger, WHAT, total.substringBefore(" ").toLongOrNull() ?: 0, Duration.ZERO)
        rows.asMaps().forEach { row ->
            val done = row.getValue("done")!!.toLong()
            // One thing done as a work tells it of one, more as of a portion
            if (done == 1L) work.advance() else work.advance(done)
            if (row["ends"] == "yes") work.ended()
            val line = told.list.last().formattedMessage
            val expected = Regex.escape("$WHAT: ${row.getValue("the log tells")}").replace("…", "\\E.+\\Q")
            assertTrue(Regex(expected).matches(line), line)
        }
    }

    private companion object {
        /** What the work is, as its lines begin. */
        const val WHAT = "the things of the scenario"
    }
}
