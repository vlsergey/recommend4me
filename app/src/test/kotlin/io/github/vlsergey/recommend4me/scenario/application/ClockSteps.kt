package io.github.vlsergey.recommend4me.scenario.application

import io.cucumber.java.After
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.clock.MovingClock
import java.time.Duration

/** The time of the world passing: the application's clock moved ahead, put back after the scenario. */
class ClockSteps(private val clock: MovingClock) {
    @When("{int} days pass") fun pass(days: Int) = clock.move(Duration.ofDays(days.toLong()))

    @After fun putBack() = clock.reset()
}
