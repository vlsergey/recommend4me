package io.github.vlsergey.recommend4me.background

import io.github.vlsergey.recommend4me.source.Begun
import java.time.Duration

/**
 * WHERE THE APPLICATION DOES WHAT IT DOES OFF A REQUEST — the works of the queue begun when they are due, the jobs of
 * the sites, the rounds done again and again, the loops as long as the application runs. Nothing of the application
 * starts a thread or a timer of its own: it asks here. In the application these are threads ([Threads], made by
 * [BackgroundThreads]); in the tests nothing runs by itself — what is started is held till the test runs it, at once,
 * on its own (user, 2026-11-18: "every background task is off in the tests"; "a test says 'now the test task', and it
 * runs at once in that test").
 */
interface Background {
    /** [task] begun at once on a thread of its own, named [name]. */
    fun start(name: String, task: () -> Unit): Started

    /** [task] begun after [delay], as [start] begins it; not begun if cancelled before. */
    fun later(name: String, delay: Duration, task: () -> Unit): Later

    /**
     * [task] done again and again as long as the application runs: the first time after [first], each next [period]
     * after the last ended. A failure of a round is told in the log, and the next round done all the same.
     */
    fun every(name: String, first: Duration, period: Duration, task: () -> Unit): Rounds

    /**
     * The [tasks] done side by side, [most] at a time at most, on threads named [name], every one waited for: what each
     * gave, in their order. A failure is rethrown after the others finish. Interrupting the caller cancels them.
     */
    fun <T> sideBySide(name: String, most: Int, tasks: List<() -> T>): List<T>
}

/** A task begun: waited for, or interrupted ([Begun], as a source's own work is given back). */
interface Started : Begun {
    /** Waits up to [timeout] for the task to end; whether it did. */
    fun await(timeout: Duration): Boolean

    /** The task's thread interrupted. */
    override fun interrupt()
}

/** A task to begin later: not begun if [cancel]led before. */
fun interface Later {
    fun cancel()
}

/** Rounds done again and again: no other begun once [stop]ped, the one under way waited for up to [wait]. */
fun interface Rounds {
    fun stop(wait: Duration)
}
