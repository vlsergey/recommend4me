package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.model.MeasuringState
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(FacetComparisons::class.java)

/**
 * One suggester in a comparison of a facet: its state, and once fitted what it tried and chose. Its title is the
 * interface's word "<method>:title".
 */
class MethodMeasure(val method: String) {
    @Volatile var state = MeasuringState.WAITING
    @Volatile var report: FitReport? = null
    @Volatile var error: String? = null
    @Volatile var millis: Long? = null
}

/** A comparison of every suggester on one facet of one source: under way until [finishedAt]. */
class FacetComparison(val startedAt: Instant, val methods: List<MethodMeasure>) {
    @Volatile var items = 0
    @Volatile var finishedAt: Instant? = null
}

/**
 * EVERY SUGGESTER FITTED ON ONE FACET FROM SCRATCH, IN THE BACKGROUND, one after another: each judged on the same works
 * held out by the same folds ([SuggestionPairs]), so their losses compare; each one's result there as soon as it is
 * fitted. Nothing is kept but the comparison of every facet last started, while the application runs: it is a
 * measuring, not data — the facet goes on with its method till the user chooses another. A comparison under way is not
 * started again.
 */
@Component
class FacetComparisons(
    private val suggestions: FacetSuggestions,
    private val plugins: Plugins,
    private val tasks: Tasks,
) {
    private val comparisons = ConcurrentHashMap<String, FacetComparison>()

    fun of(store: SourceStore, facet: String): FacetComparison? = comparisons[keyOf(store, facet)]

    fun start(store: SourceStore, facet: String): FacetComparison =
        comparisons.compute(keyOf(store, facet)) { _, running ->
            if (running != null && running.finishedAt == null) return@compute running
            FacetComparison(Instant.now(), plugins.suggesters.map { MethodMeasure(it.id) }).also { c ->
                tasks.plan(
                    Task(WholeKind.COMPARE_FIELD_METHODS, source = store.id, facet = facet),
                    null,
                    "asked",
                    priority = TaskPriority.ASKED,
                ) { reads ->
                    run(reads, store, facet, c)
                }
            }
        }!!

    private fun keyOf(store: SourceStore, facet: String) = "${store.id}/$facet"

    /**
     * Every suggester fitted on the facet's task, one after another. A boundary of the background: whatever fails — the
     * task not read — is told on every method not measured yet, and in the log.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(reads: WholeReads, store: SourceStore, facet: String, comparison: FacetComparison) {
        try {
            val task = suggestions.task(reads, store, facet)
            if (task == null) {
                comparison.methods.forEach { it.state = MeasuringState.DONE }
                return
            }
            comparison.items = task.items
            val progress =
                LoggedProgress(log, "${store.id}: the methods of $facet compared", comparison.methods.size.toLong())
            comparison.methods.forEach { measure ->
                val suggester = plugins.suggesters.firstOrNull { it.id == measure.method }
                if (suggester == null) {
                    // Measured in the background, outside any request: told in English
                    measure.error = "The method is gone"
                    measure.state = MeasuringState.FAILED
                } else measure(store, facet, task, suggester, measure)
                progress.advance()
            }
            progress.endedIfLong()
        } catch (e: Exception) {
            log.warn("{}: the methods of {} could not be compared", store.id, facet, e)
            comparison.methods
                .filter { it.state != MeasuringState.DONE }
                .forEach {
                    it.error = e.message ?: e.javaClass.simpleName
                    it.state = MeasuringState.FAILED
                }
        } finally {
            comparison.finishedAt = Instant.now()
        }
    }

    /**
     * The [suggester] fitted on the [task] from scratch — every work of the facet, a portion at a time, walked as often
     * as its fitting needs —, its [measure] told what it tried and chose, or why it failed. A boundary of a plugin:
     * whatever its fitting throws is the measure's failure, and the other methods are measured all the same.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun measure(
        store: SourceStore,
        facet: String,
        task: TaskPortions,
        suggester: FacetSuggester,
        measure: MethodMeasure,
    ) {
        measure.state = MeasuringState.MEASURING
        val started = System.currentTimeMillis()
        try {
            measure.report = suggester.fit(task, null)?.report
            measure.state = MeasuringState.DONE
        } catch (e: Exception) {
            log.warn("{}: {} could not be fitted on {}", store.id, suggester.id, facet, e)
            measure.error = e.message ?: e.javaClass.simpleName
            measure.state = MeasuringState.FAILED
        }
        measure.millis = System.currentTimeMillis() - started
        log.info(
            "{}: {} fitted on {} of {} items in {} ms: {}",
            store.id,
            suggester.id,
            facet,
            task.items,
            measure.millis,
            measure.report?.loss,
        )
    }
}
