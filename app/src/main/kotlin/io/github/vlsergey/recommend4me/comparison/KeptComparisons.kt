package io.github.vlsergey.recommend4me.comparison

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * THE COMPARISONS OF THE PAGE OF THE MODELS, KEPT AS THE PAGE SHOWS THEM (#75; owner, 2026-12-04: in the model database
 * of the type): a comparison is the work of the queue that measures it ([Task]) — of the type, the site and the facet
 * the task names —, written anew after every plugin it measured, so the last one outlives a restart; and under way
 * while its work is due ([Tasks.due]) — a work a stop left is planned again by the comparison's owner, which begins it
 * anew.
 */
@Component
class KeptComparisons(private val stores: Stores, private val tasks: Tasks, private val json: JsonMapper) {

    /** The comparison of the [work] last kept, as the page shows it ([shown] is its class of the API); none before. */
    fun <A : Any> shown(work: Task<*>, shown: Class<A>): A? =
        storeOf(work)?.comparisons?.shown(work.what, whatOf(work))?.let { json.readValue(it, shown) }

    /** The comparison of the [work] as it stands now, kept in place of the one before. */
    fun keep(work: Task<*>, shown: Any) {
        storeOf(work)?.comparisons?.keep(work.what, whatOf(work), json.writeValueAsString(shown))
    }

    /** Whether the comparison of the [work] is under way: planned, waiting its turn or running. */
    fun underWay(work: Task<*>): Boolean = tasks.due(work)

    /** The type whose model database keeps the comparison of the [work]: the one it names, or of its site. */
    private fun storeOf(work: Task<*>): TypeStore? = work.type?.let(stores::type) ?: work.source?.let(stores::typeOf)

    /** What of its kind the [work] compares: its site and facet, nothing more of a comparison of a whole type. */
    private fun whatOf(work: Task<*>) = listOfNotNull(work.source, work.facet).joinToString("/")
}
