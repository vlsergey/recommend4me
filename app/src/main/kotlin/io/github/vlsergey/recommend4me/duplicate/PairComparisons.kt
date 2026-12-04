package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.comparison.KeptComparisons
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.model.CrossValidation
import io.github.vlsergey.recommend4me.model.MeasuringState
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.scorer.Scorer
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(PairComparisons::class.java)

/**
 * What a model of pairs of a kind learns of: the [layout] of its kind's features, the [pairs], and the user's word on
 * each ([said]: true — of the kind, false — not, null — not answered).
 */
class PairLearning(val layout: PairLayout, val pairs: List<PairFeatures>, val said: List<Boolean?>)

/** One scorer in a comparison of pairs: its state, and once measured its concordance and how long it took. */
class PairMeasure(val method: String) {
    @Volatile var state = MeasuringState.WAITING
    @Volatile var concordance: Double? = null
    @Volatile var error: Double? = null
    @Volatile var failure: String? = null
    @Volatile var millis: Long? = null
}

/** A comparison of every scorer on one kind of pairs: under way until [finishedAt]. */
class PairComparison(val startedAt: Instant, val methods: List<PairMeasure>) {
    /** The pairs the user answered on, of which the scorers were measured. */
    @Volatile var answered = 0
    @Volatile var finishedAt: Instant? = null
}

/**
 * EVERY SCORER MEASURED ON ONE KIND OF PAIRS, IN THE BACKGROUND (owner, 2026-11-30: on the page of the models the ways
 * compared for both searches, of the works' duplicates and of the authors'; the pairs told by the same models as the
 * grades and interest): each measured on the folds of the pairs answered as its model of the pairs is fitted
 * ([ScoredPairs.measure]) — the same folds for every scorer, so their measures compare —, the concordance of its
 * parameter the folds choose told: of the pairs said of the kind and those said not, the share it puts the first above.
 * The comparison of every kind last started is kept as the page shows it ([KeptComparisons]) — the kind goes on with
 * its scorer till the user chooses another. A comparison under way is not started again.
 */
@Component
class PairComparisons(
    private val plugins: Plugins,
    private val tasks: Tasks,
    private val stores: Stores,
    private val kept: KeptComparisons,
) {
    // A comparison of the works' duplicates the last run of the application left under way: begun anew by the queue
    // at its start (the authors' is begun anew by their search, which reads what it learns of)
    init {
        tasks.resumption.resumes(WholeKind.COMPARE_PAIR_METHODS) { left, _ ->
            left.work.type?.let(stores::type)?.let(::startOfWorks)
        }
    }

    /**
     * The comparison of the plugins on the pairs of the [type] — of the [authors], else of the works — last started;
     * none before any.
     */
    fun of(type: TypeStore, authors: Boolean): ApiPairComparison? =
        kept.shown(workOf(type, authors), ApiPairComparison::class.java)

    /**
     * The comparison of the plugins on the works' duplicates of the [type], of what the model of one work learns of:
     * the pairs answered, as they are kept; the one under way, if there is one.
     */
    @Synchronized
    fun startOfWorks(type: TypeStore): ApiPairComparison {
        val work = Task(WholeKind.COMPARE_PAIR_METHODS, type = type.id)
        under(work)?.let {
            return it
        }
        val comparison = begun(work)
        tasks.plan(work, null, "asked", priority = TaskPriority.ASKED) {
            run(work, type, comparison) {
                val answered = type.duplicates.reads.answered()
                PairModels.learning(answered.map { it.first }, answered.associate { (c, word) -> c.pair to word }).first
            }
        }
        return comparison.toApi()
    }

    /**
     * The comparison of the plugins on the authors' duplicates of the [type], of what the [learning] reads; the one
     * under way, if there is one.
     */
    @Synchronized
    fun startOfAuthors(type: TypeStore, learning: (WholeReads) -> PairLearning): ApiPairComparison {
        val work = Task(WholeKind.COMPARE_AUTHOR_PAIR_METHODS, type = type.id)
        under(work)?.let {
            return it
        }
        val comparison = begun(work)
        tasks.plan(work, null, "asked", priority = TaskPriority.ASKED) { reads ->
            run(work, type, comparison) { learning(reads) }
        }
        return comparison.toApi()
    }

    /** The comparison of the [work] under way, as last kept; null of none. */
    private fun under(work: Task<WholeKind>): ApiPairComparison? =
        if (kept.underWay(work)) kept.shown(work, ApiPairComparison::class.java) else null

    /** A comparison of the [work] begun of every plugin installed, kept as it stands. */
    private fun begun(work: Task<WholeKind>): PairComparison =
        PairComparison(Instant.now(), plugins.scorers.map { PairMeasure(it.id) }).also { kept.keep(work, it.toApi()) }

    /** The work comparing the plugins on the pairs of the [type]: of the [authors], else of the works. */
    private fun workOf(type: TypeStore, authors: Boolean) =
        Task(if (authors) WholeKind.COMPARE_AUTHOR_PAIR_METHODS else WholeKind.COMPARE_PAIR_METHODS, type = type.id)

    /**
     * Every scorer measured, one after another. A boundary of the background: whatever fails — what it learns of not
     * read — is told on every scorer not measured yet, and in the log.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(work: Task<WholeKind>, type: TypeStore, comparison: PairComparison, learning: () -> PairLearning) {
        try {
            val learnt = learning()
            comparison.answered = learnt.said.count { it != null }
            val progress =
                LoggedProgress(log, "${type.id}: the scorers of pairs compared", comparison.methods.size.toLong())
            // Every measure of a scorer installed: the plugins are those of the application's start
            comparison.methods.forEach { m ->
                measure(type, plugins.scorers.first { it.id == m.method }, learnt, m)
                kept.keep(work, comparison.toApi())
                progress.advance()
            }
            progress.endedIfLong()
        } catch (e: Exception) {
            log.warn("{}: the scorers of pairs could not be compared", type.id, e)
            comparison.methods
                .filter { it.state != MeasuringState.DONE }
                .forEach {
                    it.failure = e.message ?: e.javaClass.simpleName
                    it.state = MeasuringState.FAILED
                }
        } finally {
            comparison.finishedAt = Instant.now()
            kept.keep(work, comparison.toApi())
        }
    }

    /**
     * The [scorer] measured on the [learning], told to [measure]: the concordance of its parameter the folds choose. A
     * boundary of a plugin: its failure is the measure's.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun measure(type: TypeStore, scorer: Scorer, learning: PairLearning, measure: PairMeasure) {
        measure.state = MeasuringState.MEASURING
        val started = System.currentTimeMillis()
        try {
            val chosen = CrossValidation.choose(ScoredPairs.measure(scorer, learning))
            measure.concordance = chosen?.metrics?.concordance
            measure.error = chosen?.metrics?.concordanceSe
            measure.state = MeasuringState.DONE
        } catch (e: Exception) {
            log.warn("{}: {} could not be measured", type.id, scorer.id, e)
            measure.failure = e.message ?: e.javaClass.simpleName
            measure.state = MeasuringState.FAILED
        }
        measure.millis = System.currentTimeMillis() - started
        log.info("{}: {} measured on pairs in {} ms: {}", type.id, scorer.id, measure.millis, measure.concordance)
    }
}

/** The comparison as the page of the models shows it: every scorer's concordance of the pairs held out. */
private fun PairComparison.toApi() =
    ApiPairComparison(
        startedAt = startedAt.atOffset(ZoneOffset.UTC),
        finishedAt = finishedAt?.atOffset(ZoneOffset.UTC),
        answered = answered,
        methods =
            methods.map { m ->
                MethodQuality(
                    method = m.method,
                    state = MethodQuality.State.valueOf(m.state.name),
                    error = m.failure,
                    millis = m.millis,
                    quality = m.concordance?.let { ModelQuality(ModelQuality.Measure.CONCORDANCE, it, m.error) },
                    settings = emptyMap(),
                )
            },
    )
