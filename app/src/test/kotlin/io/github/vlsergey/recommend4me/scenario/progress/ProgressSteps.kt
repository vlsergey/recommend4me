package io.github.vlsergey.recommend4me.scenario.progress

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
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
    private var work: LoggedProgress? = null

    /** The lines the work told so far. */
    private fun lines(): List<String> = told.list.map { it.formattedMessage }

    @After
    fun detached() {
        logger.detachAppender(told)
    }

    @Given("a work of {int} things telling its progress every moment")
    fun counted(total: Int) {
        work = LoggedProgress(logger, WHAT, total.toLong(), Duration.ZERO)
    }

    @Given("a work of a total not known telling its progress every moment")
    fun uncounted() {
        work = LoggedProgress(logger, WHAT, 0, Duration.ZERO)
    }

    @When("{int} of them is/are done") fun done(count: Int) = repeat(count) { work!!.advance() }

    @When("the other {int} are done and the work ends")
    fun ended(count: Int) {
        work!!.advance(count.toLong())
        work!!.ended()
    }

    @Then("the log tells {string} and when the work is to end")
    fun toEnd(done: String) {
        val line = lines().last()
        assertTrue(line.startsWith("$WHAT: $done in ") && "to end in " in line, line)
    }

    @Then("the log tells {string}")
    fun tells(done: String) {
        val line = lines().last()
        assertTrue(line.startsWith("$WHAT: $done in "), line)
    }

    @Then("the log tells {string} and that the total is not known")
    fun notKnown(done: String) {
        val line = lines().last()
        assertTrue(line.startsWith("$WHAT: $done in ") && line.endsWith("the total not known"), line)
    }

    private companion object {
        /** What the work is, as its lines begin. */
        const val WHAT = "the things of the scenario"
    }
}
