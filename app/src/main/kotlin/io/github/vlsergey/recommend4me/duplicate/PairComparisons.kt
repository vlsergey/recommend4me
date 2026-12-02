package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.model.CrossValidation
import io.github.vlsergey.recommend4me.model.MeasuringState
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.scorer.Scorer
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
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
 * Nothing is kept but the comparison of every kind last started, while the application runs: it is a measuring, not
 * data — the kind goes on with its scorer till the user chooses another. A comparison under way is not started again.
 */
@Component
class PairComparisons(private val plugins: Plugins, private val tasks: Tasks) {
    private val comparisons = ConcurrentHashMap<String, PairComparison>()

    /** The comparison of the plugins on the works' duplicates of the [type] last started; none before any. */
    fun ofWorks(type: TypeStore): PairComparison? = comparisons[key(type, WholeKind.COMPARE_PAIR_METHODS)]

    /** The comparison of the plugins on the authors' duplicates of the [type] last started; none before any. */
    fun ofAuthors(type: TypeStore): PairComparison? = comparisons[key(type, WholeKind.COMPARE_AUTHOR_PAIR_METHODS)]

    /** The comparison of the plugins on the works' duplicates of the [type], of what the [learning] reads. */
    fun startOfWorks(type: TypeStore, learning: (WholeReads) -> PairLearning?): PairComparison =
        start(key(type, WholeKind.COMPARE_PAIR_METHODS)) { c ->
            tasks.plan(
                Task(WholeKind.COMPARE_PAIR_METHODS, type = type.id),
                null,
                "asked",
                priority = TaskPriority.ASKED,
            ) { reads ->
                run(type, c) { learning(reads)?.let { mapOf("" to it) } }
            }
        }

    /**
     * The comparison of the plugins on the authors' duplicates of the [type], of what the [learning] reads: of every
     * variant of the features by its suffix ([WITH_TEXTS]).
     */
    fun startOfAuthors(type: TypeStore, learning: (WholeReads) -> Map<String, PairLearning>?): PairComparison =
        start(key(type, WholeKind.COMPARE_AUTHOR_PAIR_METHODS), VARIANTS) { c ->
            tasks.plan(
                Task(WholeKind.COMPARE_AUTHOR_PAIR_METHODS, type = type.id),
                null,
                "asked",
                priority = TaskPriority.ASKED,
            ) { reads ->
                run(type, c) { learning(reads) }
            }
        }

    /** The comparison under way of the [key], or one begun of every plugin installed, planned by [plan]. */
    private fun start(
        key: String,
        variants: List<String> = listOf(""),
        plan: (PairComparison) -> Unit,
    ): PairComparison =
        comparisons.compute(key) { _, running ->
            if (running != null && running.finishedAt == null) return@compute running
            PairComparison(Instant.now(), variants.flatMap { v -> plugins.scorers.map { PairMeasure(it.id + v) } })
                .also(plan)
        }!!

    private fun key(type: TypeStore, kind: WholeKind) = "${type.id}/$kind"

    /**
     * Every scorer measured, one after another. A boundary of the background: whatever fails — what it learns of not
     * read — is told on every scorer not measured yet, and in the log.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(type: TypeStore, comparison: PairComparison, learning: () -> Map<String, PairLearning>?) {
        try {
            val variants = learning().orEmpty()
            comparison.answered = variants[""]?.said?.count { it != null } ?: 0
            val progress =
                LoggedProgress(log, "${type.id}: the scorers of pairs compared", comparison.methods.size.toLong())
            comparison.methods.forEach { m ->
                val suffix = VARIANTS.last { m.method.endsWith(it) }
                val learnt = variants[suffix]
                val scorer = plugins.scorers.firstOrNull { it.id == m.method.removeSuffix(suffix) }
                if (scorer == null || learnt == null) {
                    // Measured in the background, outside any request: told in English
                    m.failure = if (scorer == null) "The scorer is gone" else "No pair to learn of"
                    m.state = MeasuringState.FAILED
                } else measure(type, scorer, learnt, m)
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
        log.info("{}: {} measured on pairs in {} ms: {}", type.id, measure.method, measure.millis, measure.concordance)
    }

    companion object {
        /**
         * The suffix of a scorer measured with what the texts of the two of every pair are made of (owner, 2026-12-02:
         * an experiment, [io.github.vlsergey.recommend4me.manner.TextPairs]).
         */
        const val WITH_TEXTS = " +texts"

        /**
         * The variants of the features every scorer of the authors' pairs is measured on: as the search reads them, and
         * with the texts.
         */
        private val VARIANTS = listOf("", WITH_TEXTS)
    }
}

/** The comparison as the page of the models shows it: every scorer's concordance of the pairs held out. */
fun PairComparison.toApi() =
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
