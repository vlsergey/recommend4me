package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.api.model.FacetComparison as ApiFacetComparison
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.comparison.AskedComparisons
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.model.MeasuringState
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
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
 * fitted. The comparison of every facet last started is kept as the page shows it ([AskedComparisons]) — the facet goes
 * on with its method till the user chooses another. A comparison under way is not started again.
 */
@Component
class FacetComparisons(
    private val suggestions: FacetSuggestions,
    private val plugins: Plugins,
    private val tasks: Tasks,
    private val stores: Stores,
    private val kept: AskedComparisons,
) {
    // A comparison the last run of the application left under way: begun anew by the queue at its start, what waits
    // dated in the comparisons' own rows
    init {
        tasks.resumption.resumes(WholeKind.COMPARE_FIELD_METHODS) { left, _ ->
            left.work.source?.let(stores::source)?.let(::plan)
        }
    }

    fun of(store: SourceStore, facet: String): ApiFacetComparison? =
        kept.shown(workOf(store), facet, ApiFacetComparison::class.java)

    /** The comparison of the methods of the [facet] of the [store] asked for, unless one is under way. */
    @Synchronized
    fun start(store: SourceStore, facet: String): ApiFacetComparison {
        val work = workOf(store)
        if (kept.underWay(work, facet))
            of(store, facet)?.let {
                return it
            }
        // To the microsecond the database keeps it to: the comparison begun is told begun as it was asked
        val asked = Instant.now().truncatedTo(ChronoUnit.MICROS)
        val comparison = FacetComparison(asked, plugins.suggesters.map { MethodMeasure(it.id) })
        kept.asked(work, facet, comparison.toApi(), comparison.startedAt)
        plan(store)
        return comparison.toApi()
    }

    /** The comparisons of the facets of the [store] asked for compared, the one asked longest ago first. */
    private fun plan(store: SourceStore) {
        val work = workOf(store)
        tasks.plan(work, null, "asked", priority = TaskPriority.ASKED) { reads ->
            while (true) {
                val (facet, asked) = kept.waiting(work) ?: break
                run(work, reads, store, facet, FacetComparison(asked, plugins.suggesters.map { MethodMeasure(it.id) }))
                kept.compared(work, facet, asked)
            }
        }
    }

    private fun workOf(store: SourceStore) = Task(WholeKind.COMPARE_FIELD_METHODS, source = store.id)

    /**
     * Every suggester fitted on the facet's task, one after another. A boundary of the background: whatever fails — the
     * task not read — is told on every method not measured yet, and in the log.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(
        work: Task<WholeKind>,
        reads: WholeReads,
        store: SourceStore,
        facet: String,
        comparison: FacetComparison,
    ) {
        try {
            val task = suggestions.task(reads, store, facet)
            if (task == null) {
                comparison.methods.forEach { it.state = MeasuringState.DONE }
                return
            }
            comparison.items = task.items
            val progress =
                LoggedProgress(log, "${store.id}: the methods of $facet compared", comparison.methods.size.toLong())
            // The suggesters of the application's start: every method measured is one of them
            comparison.methods.forEach { measure ->
                measure(store, facet, task, plugins.suggesters.first { it.id == measure.method }, measure)
                kept.keep(work, facet, comparison.toApi())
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
            kept.keep(work, facet, comparison.toApi())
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

/** The comparison as the page of the models shows it: every method's loss on the works held out, and what it chose. */
private fun FacetComparison.toApi() =
    ApiFacetComparison(
        startedAt = startedAt.atOffset(ZoneOffset.UTC),
        finishedAt = finishedAt?.atOffset(ZoneOffset.UTC),
        items = items,
        methods =
            methods.map { m ->
                MethodQuality(
                    method = m.method,
                    state = MethodQuality.State.valueOf(m.state.name),
                    error = m.error,
                    millis = m.millis,
                    quality = m.report?.let { ModelQuality(ModelQuality.Measure.LOSS, it.loss, it.lossError) },
                    settings = m.report?.chosen.orEmpty(),
                )
            },
    )
