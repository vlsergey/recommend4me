package io.github.vlsergey.recommend4me.scenario.application

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import java.time.Duration
import org.springframework.boot.SpringApplication
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ConfigurableApplicationContext

/** The application as a whole: its start, as its every part hears of it, and what the start plans done. */
class ApplicationSteps(private val context: ConfigurableApplicationContext, private val background: HeldBackground) {

    /** The application ready again, as after a start: every part that decides of the data at a start does. */
    @When("the application starts again")
    fun startsAgain() {
        ready()
        background.run()
    }

    /**
     * The application ready again, as after a start, what the start begins or plans held: a job it goes on with runs
     * till the scenario stops it, a work it plans waits for the background.
     */
    @When("the application starts again, the background not run yet")
    fun ready() = context.publishEvent(ApplicationReadyEvent(SpringApplication(), arrayOf(), context, Duration.ZERO))
}
