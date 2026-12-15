package io.github.vlsergey.recommend4me.comparison

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import java.time.Instant
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * THE COMPARISONS OF ONE OF MANY THINGS OF A SITE — the methods of one of its facets —, kept as the page shows them as
 * [KeptComparisons] keeps the others, by what they compare after the site (owner, 2026-12-15: "task arguments are not
 * allowed; only an anchor, and it must be a date"): a comparison keeps when it was asked for and when it was compared,
 * waiting between the two, and one work of the site ([Task] of its kind and site) compares what waits, the one asked
 * longest ago first.
 */
@Component
class AskedComparisons(private val stores: Stores, private val json: JsonMapper) {

    /** The comparison of the [work] of [what] of its site last kept, as the page shows it; none before. */
    fun <A : Any> shown(work: Task<*>, what: String, shown: Class<A>): A? =
        repository(work)?.shown(work.what, ofSite(work, what))?.let { json.readValue(it, shown) }

    /** The comparison of the [work] of [what] of its site as it stands now, kept in place of the one before. */
    fun keep(work: Task<*>, what: String, shown: Any) {
        repository(work)?.keep(work.what, ofSite(work, what), json.writeValueAsString(shown))
    }

    /** The comparison of the [work] of [what] of its site asked for [at], as [shown]: it waits to be compared. */
    fun asked(work: Task<*>, what: String, shown: Any, at: Instant) {
        repository(work)?.asked(work.what, ofSite(work, what), json.writeValueAsString(shown), at)
    }

    /** The comparison of the [work] of [what] of its site compared as it was asked for [at]. */
    fun compared(work: Task<*>, what: String, at: Instant) {
        repository(work)?.compared(work.what, ofSite(work, what), at)
    }

    /** Of the comparisons of the [work]'s site, the one waiting longest — what it compares — and when it was asked. */
    fun waiting(work: Task<*>): Pair<String, Instant>? =
        repository(work)?.waiting(work.what, ofSite(work, ""))?.let {
            it.first.removePrefix(ofSite(work, "")) to it.second
        }

    /** Whether the comparison of the [work] of [what] of its site waits to be compared or is being compared. */
    fun underWay(work: Task<*>, what: String): Boolean = repository(work)?.waits(work.what, ofSite(work, what)) == true

    /** The comparisons kept in the model database of the type of the [work]'s site. */
    private fun repository(work: Task<*>): ComparisonRepository? = work.source?.let(stores::typeOf)?.comparisons

    /** What of its kind a comparison of the [work] compares: [what] of its site. */
    private fun ofSite(work: Task<*>, what: String) = "${work.source}/$what"
}
