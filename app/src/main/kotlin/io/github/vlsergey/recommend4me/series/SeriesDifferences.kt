package io.github.vlsergey.recommend4me.series

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(SeriesDifferences::class.java)

/**
 * THE WORD "DIFFERENT" ON TWO WORKS LATER BROUGHT INTO ONE SERIES TAKEN BACK — by the sites, or by the user's words
 * "one series" one after another; of two works of one series already the word is refused as it is said (owner,
 * 2026-12-16: "if they are in one series, marking them different must be forbidden") —: the series is stronger than the
 * word (owner, 2026-11-20: "the site is stronger than a hand-made 'not a series'"), and two works can be no pair of
 * different works and of one series at once, nor teach the models both. Taken back in the journal, told apart there
 * from a word the user took back. Done in the queue, of every type at once: a word "different" keeps when it was last
 * checked against the series of its works (owner, 2026-12-15: "task arguments are not allowed"), and waits once a work
 * of the two is brought together with others into one normalized series ([WorkSeriesJoinEvent] — whatever made it: a
 * site's series written, a third work joining two, the user's groups); works only taken apart bring no two works into
 * one series, and nothing is checked of them. Till then the word is not heeded: of two works of one series it is read
 * as "one series" ([io.github.vlsergey.recommend4me.duplicate.PairAnswers]).
 */
@Component
class SeriesDifferences(private val stores: Stores, private val tasks: Tasks) {

    // What the last run of the application left undone of it planned again by the queue
    init {
        tasks.resumption.resumes(WORK) { _, reason -> plan(reason) }
    }

    /** Words "different" waiting to be checked — what the data say —: checked. */
    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        if (stores.workRelations.seriesCheckWaits(1).isNotEmpty()) plan("start")
    }

    /** Works brought together into one series: the words "different" on them checked again. */
    @EventListener
    fun seriesJoined(event: WorkSeriesJoinEvent) {
        if (event.works.isEmpty()) return
        stores.workRelations.seriesChanged(event.works)
        plan("regrouped")
    }

    private fun plan(reason: String) =
        // Due at once, no quiet: a quiet put off by every write of the sites' items never comes; planned again while it
        // waits its turn, it is that one
        tasks.plan(Task(WORK), Instant.now(), reason) {
            val at = Instant.now()
            val pairs = stores.workRelations.seriesCheckWaits(PORTION)
            if (pairs.isNotEmpty()) {
                stores.types.forEach { erase(it, pairs) }
                stores.workRelations.seriesChecked(pairs, at)
                if (pairs.size == PORTION) tasks.again("portion")
            }
        }

    /** Of the words "different" on the [pairs] of works, those on two works of one series of the [type] taken back. */
    fun erase(type: TypeStore, pairs: Collection<Pair<Long, Long>>) {
        val started = System.currentTimeMillis()
        if (pairs.isEmpty()) return
        val series = type.series.ofWorks(pairs.flatMap { listOf(it.first, it.second) })
        val within = pairs.filter { (x, y) -> series[x]?.let { it == series[y] } == true }
        val items = type.works.itemsOf(within.flatMap { listOf(it.first, it.second) })
        val now = Instant.now()
        var taken = 0
        within.forEach { (x, y) ->
            val a = items[x]?.firstOrNull() ?: return@forEach
            val b = items[y]?.firstOrNull() ?: return@forEach
            type.links.takeBackOfSeries(a, b, now)
            taken++
        }
        log.info(
            "{}: of {} words \"different\", {} on two works of one series taken back, in {} ms",
            type.id,
            pairs.size,
            taken,
            System.currentTimeMillis() - started,
        )
    }

    companion object {
        /** The work of the queue taking the words back. */
        private val WORK = KeyedKind.ERASE_DIFFERENT_IN_SERIES

        /** The words a turn checks. */
        private const val PORTION = 1000

        /**
         * Of the [pairs] of items, those whose works are of one series — by the sites, by the user's words "one series"
         * or a chain of them —: the word "different" is refused on them. The series kept read by the works.
         */
        fun ofOneSeries(type: TypeStore, pairs: Collection<Pair<ItemKey, ItemKey>>): Set<Pair<ItemKey, ItemKey>> {
            if (pairs.isEmpty()) return emptySet()
            val works = type.works.worksOf(pairs.flatMap { listOf(it.first, it.second) })
            val ofWork = type.series.ofWorks(works.values)
            return pairs.filterTo(HashSet()) { (a, b) ->
                val x = works[a]
                val y = works[b]
                x != null && y != null && x != y && ofWork[x]?.let { it == ofWork[y] } == true
            }
        }
    }
}
