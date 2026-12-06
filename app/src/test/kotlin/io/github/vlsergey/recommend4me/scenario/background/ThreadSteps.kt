package io.github.vlsergey.recommend4me.scenario.background

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.BackgroundThreads
import io.github.vlsergey.recommend4me.background.Threads
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The background of the application as it runs outside the tests, its threads ([Threads], owner, 2026-12-03: "the rest
 * we try to cover"): the scenarios hold their background and run it when they say; here the threads themselves, made as
 * the application makes them ([BackgroundThreads]), closed after the scenario. What is started runs on a thread of its
 * own; a later one waits for its delay; the waits here are of real threads, bounded.
 */
class ThreadSteps {
    private var threads: Threads? = null

    /** How many times the work begun later and taken back before its time began. */
    private val began = AtomicInteger()

    private val background
        get() = threads!!

    @Given("the background's threads, made as the application makes them")
    fun made() {
        threads = BackgroundThreads().background() as Threads
    }

    @Then("a work started runs on a thread of its own, awaited")
    fun started() {
        val ran = CountDownLatch(1)
        assertTrue(background.start("started") { ran.countDown() }.await(WAIT))
        assertTrue(ran.await(SECONDS, TimeUnit.SECONDS))
    }

    @Then("a work started and waiting ends once interrupted")
    fun interrupted() {
        val waiting = background.start("waiting") { runCatching { Thread.sleep(WAIT.toMillis()) } }
        waiting.interrupt()
        assertTrue(waiting.await(WAIT), "an interrupted work ends")
    }

    @Then("a work begun later begins once its delay passes")
    fun later() {
        val later = CountDownLatch(1)
        background.later("later", Duration.ofMillis(1)) { later.countDown() }
        assertTrue(later.await(SECONDS, TimeUnit.SECONDS))
    }

    @When("a work begun later is taken back before its time")
    fun takenBack() {
        background.later("never", WAIT) { began.incrementAndGet() }.cancel()
    }

    @Then("the rounds go on after a round that failed, till they are stopped")
    fun rounds() {
        val rounds = AtomicInteger()
        val twice = CountDownLatch(2)
        val going =
            background.every("rounds", Duration.ZERO, Duration.ofMillis(1)) {
                twice.countDown()
                if (rounds.incrementAndGet() == 1) error("the first round fails")
            }
        assertTrue(twice.await(SECONDS, TimeUnit.SECONDS), "a round after the failing one")
        going.stop(WAIT)
    }

    @Then("the works side by side give every result in the order asked, a failure its own cause, none of nothing")
    fun sideBySide() {
        assertEquals(listOf(1, 2, 3), background.sideBySide("side", 2, listOf({ 1 }, { 2 }, { 3 })))
        assertFailsWith<IllegalStateException> {
            background.sideBySide("failing", 2, listOf({ 1 }, { error("a task fails") }))
        }
        assertEquals(emptyList(), background.sideBySide("none", 2, emptyList<() -> Int>()))
    }

    @Then("the work taken back never began") fun neverBegan() = assertEquals(0, began.get())

    @After
    fun closed() {
        threads?.close()
        threads = null
    }

    private companion object {
        val WAIT: Duration = Duration.ofSeconds(10)
        const val SECONDS = 10L
    }
}
