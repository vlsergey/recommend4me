package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * THE SITE'S FANDOMS WORKS HAVE THAT ARE BOUND TO NO UNIVERSE, BOUND IN THE QUEUE: the fandoms of the works written are
 * bound at once ([FandomNormalization.itemsChanged]); those of works written with no event — a migration of a source's
 * file keying them anew — are found as the unused ones are ([UnusedFandoms]) and bound here as those of the works
 * written are ([FandomNormalization.bindOf]), those bound since passed over, [PORTION] a run, the rest planned again
 * after it. The fandoms waiting are kept with the work of the queue of their source.
 */
@Component
class SiteFandomsLeft(private val tasks: Tasks, private val normalization: FandomNormalization) {

    // What the last run of the application left undone of it: planned again by the queue at its start, of the fandoms
    // the queue kept
    init {
        tasks.resumption.resumes(KeyedKind.BIND_SITE_FANDOMS) { left, reason ->
            left.work.source?.let { plan(it, reason) }
        }
    }

    /** The site's fandoms [keys] of the [source], of works but bound to no universe, bound later in the queue. */
    fun ask(source: String, keys: Collection<String>) {
        tasks.keys.want(work(source), keys)
        plan(source, "fandoms")
    }

    /** The work of the queue binding the site's fandoms of the [source] the queue keeps with it. */
    private fun work(source: String) = Task(KeyedKind.BIND_SITE_FANDOMS, source = source)

    /** The site's fandoms of the [source] the queue keeps with its work bound, a portion a run. */
    private fun plan(source: String, reason: String) =
        tasks.plan(work(source), Instant.now(), reason) {
            val work = work(source)
            val wanted = tasks.keys.wanted(work)
            val taken = wanted.take(PORTION)
            normalization.bindOf(source, taken.toSet())
            tasks.keys.done(work, taken)
            if (taken.size < wanted.size) tasks.again("portion")
        }

    private companion object {
        /** The site's fandoms a run binds at most. */
        const val PORTION = 500
    }
}
