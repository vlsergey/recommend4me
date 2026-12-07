package io.github.vlsergey.recommend4me.scenario.background

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Then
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

    private val background
        get() = threads!!

    /** What the threads are given, by the words a row names it with: what it does, and how that is seen. */
    private val behaviours: Map<String, Pair<String, () -> Unit>> =
        mapOf(
            "a work started" to ("runs on a thread of its own, awaited" to ::started),
            "a work started and waiting, interrupted" to ("ends" to ::interrupted),
            "a work begun later" to ("begins once its delay passes" to ::later),
            "a work begun later, taken back before its time" to ("never begins" to ::takenBack),
            "a round that failed" to ("the rounds go on after it, till they are stopped" to ::rounds),
            "works side by side" to
                ("give every result in the order asked, a failure its own cause, none of nothing" to ::sideBySide),
        )

    /**
     * The background's threads made as the application makes them, a row a thing they are given — every one of them —
     * and what it does.
     */
    @Then("the background's threads, made as the application makes them, do:")
    fun made(rows: DataTable) {
        threads = BackgroundThreads().background() as Threads
        val told = rows.asMaps().associate { it.getValue("given")!! to it.getValue("does")!! }
        assertEquals(behaviours.mapValues { it.value.first }, told)
        told.keys.forEach { behaviours.getValue(it).second() }
    }

    /** Runs on a thread of its own, awaited. */
    private fun started() {
        val ran = CountDownLatch(1)
        assertTrue(background.start("started") { ran.countDown() }.await(WAIT))
        assertTrue(ran.await(SECONDS, TimeUnit.SECONDS))
    }

    /** Ends once interrupted. */
    private fun interrupted() {
        val waiting = background.start("waiting") { runCatching { Thread.sleep(WAIT.toMillis()) } }
        waiting.interrupt()
        assertTrue(waiting.await(WAIT), "an interrupted work ends")
    }

    /** Begins once its delay passes. */
    private fun later() {
        val later = CountDownLatch(1)
        background.later("later", Duration.ofMillis(1)) { later.countDown() }
        assertTrue(later.await(SECONDS, TimeUnit.SECONDS))
    }

    /** Never begins: its time is far beyond the scenario's, and it begins at none of it. */
    private fun takenBack() {
        val began = AtomicInteger()
        background.later("never", WAIT) { began.incrementAndGet() }.cancel()
        later()
        assertEquals(0, began.get())
    }

    /** The rounds go on after a round that failed, till they are stopped. */
    private fun rounds() {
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

    /** Every result in the order asked, a failure its own cause, none of nothing. */
    private fun sideBySide() {
        assertEquals(listOf(1, 2, 3), background.sideBySide("side", 2, listOf({ 1 }, { 2 }, { 3 })))
        assertFailsWith<IllegalStateException> {
            background.sideBySide("failing", 2, listOf({ 1 }, { error("a task fails") }))
        }
        assertEquals(emptyList(), background.sideBySide("none", 2, emptyList<() -> Int>()))
    }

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
