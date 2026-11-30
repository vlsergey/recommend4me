package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelQuality
import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.model.MeasuringState
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(PairComparisons::class.java)

/**
 * What a model of pairs of a kind learns of: the [layout] of its kind's features, the [pairs], and the user's word on
 * each ([said]: true — of the kind, false — not, null — not answered).
 */
class PairLearning(val layout: PairLayout, val pairs: List<PairFeatures>, val said: List<Boolean?>)

/** One plugin of pairs in a comparison: its state, and once measured its concordance and how long it took. */
class PairMeasure(val method: String) {
    @Volatile var state = MeasuringState.WAITING
    @Volatile var concordance: Double? = null
    @Volatile var error: Double? = null
    @Volatile var failure: String? = null
    @Volatile var millis: Long? = null
}

/** A comparison of every plugin of pairs on one kind of pairs: under way until [finishedAt]. */
class PairComparison(val startedAt: Instant, val methods: List<PairMeasure>) {
    /** The pairs the user answered on, of which the plugins were measured. */
    @Volatile var answered = 0
    @Volatile var finishedAt: Instant? = null
}

/**
 * EVERY PLUGIN OF PAIRS MEASURED ON ONE KIND OF PAIRS, IN THE BACKGROUND (owner, 2026-11-30: on the page of the models
 * the plugins compared for both searches, of the works' duplicates and of the authors'): each fitted on what the kind
 * learns of ([PairLearning]) without a fold of the pairs answered, in turn, the fold scored by it — the same folds for
 * every plugin, so their measures compare —, and its concordance told: of the pairs said of the kind and those said
 * not, the share it puts the first above. Nothing is kept but the comparison of every kind last started, while the
 * application runs: it is a measuring, not data — the kind goes on with its plugin till the user chooses another. A
 * comparison under way is not started again.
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
                run(type, c) { learning(reads) }
            }
        }

    /** The comparison of the plugins on the authors' duplicates of the [type], of what the [learning] reads. */
    fun startOfAuthors(type: TypeStore, learning: (WholeReads) -> PairLearning?): PairComparison =
        start(key(type, WholeKind.COMPARE_AUTHOR_PAIR_METHODS)) { c ->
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
    private fun start(key: String, plan: (PairComparison) -> Unit): PairComparison =
        comparisons.compute(key) { _, running ->
            if (running != null && running.finishedAt == null) return@compute running
            PairComparison(Instant.now(), plugins.pairModels.map { PairMeasure(it.id) }).also(plan)
        }!!

    private fun key(type: TypeStore, kind: WholeKind) = "${type.id}/$kind"

    /**
     * Every plugin measured, one after another. A boundary of the background: whatever fails — what it learns of not
     * read — is told on every plugin not measured yet, and in the log.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun run(type: TypeStore, comparison: PairComparison, learning: () -> PairLearning?) {
        try {
            val learnt = learning()
            comparison.answered = learnt?.said?.count { it != null } ?: 0
            comparison.methods.forEach { m ->
                val model = plugins.pairModels.firstOrNull { it.id == m.method }
                if (model == null || learnt == null) {
                    // Measured in the background, outside any request: told in English
                    m.failure = if (model == null) "The plugin is gone" else "No pair to learn of"
                    m.state = MeasuringState.FAILED
                } else measure(type, model, learnt, m)
            }
        } catch (e: Exception) {
            log.warn("{}: the plugins of pairs could not be compared", type.id, e)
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
     * The [model] measured on the [learning], told to [measure]. A boundary of a plugin: its failure is the measure's.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun measure(type: TypeStore, model: PairModel, learning: PairLearning, measure: PairMeasure) {
        measure.state = MeasuringState.MEASURING
        val started = System.currentTimeMillis()
        try {
            val folds = PairQuality.folds(model, learning)
            measure.concordance = folds.takeIf { it.isNotEmpty() }?.average()
            measure.error = folds.takeIf { it.size > 1 }?.let(PairQuality::standardError)
            measure.state = MeasuringState.DONE
        } catch (e: Exception) {
            log.warn("{}: {} could not be measured", type.id, model.id, e)
            measure.failure = e.message ?: e.javaClass.simpleName
            measure.state = MeasuringState.FAILED
        }
        measure.millis = System.currentTimeMillis() - started
        log.info("{}: {} measured on pairs in {} ms: {}", type.id, model.id, measure.millis, measure.concordance)
    }
}

/**
 * HOW WELL A PLUGIN OF PAIRS TELLS A KIND, of the pairs held out: the answered pairs dealt into [FOLDS] by their
 * places, each fold left out of the fitting in its turn and scored by the model of the rest — of no pair said of the
 * kind, the plugin's model before any answer —; of a fold, the share of its pairs said of the kind and said not that
 * the model puts the first above (a tie a half). A fold of one word alone tells nothing.
 */
internal object PairQuality {
    private const val FOLDS = 5
    private const val TIE = 0.5

    /** The concordance of every fold that tells one. */
    fun folds(model: PairModel, learning: PairLearning): List<Double> {
        val answered = learning.said.indices.filter { learning.said[it] != null }
        return (0 until minOf(FOLDS, answered.size)).mapNotNull { fold ->
            val held = answered.filterIndexed { k, _ -> k % FOLDS == fold }.toSet()
            val kept = learning.pairs.indices.filter { it !in held }
            val fitted = model.fit(learning.layout, kept.map { learning.pairs[it] }, kept.map { learning.said[it] })
            val scorer = (fitted ?: model.prior()).scorer(learning.layout)
            val yes = held.filter { learning.said[it] == true }.map { scorer.chance(learning.pairs[it]) }
            val no = held.filter { learning.said[it] == false }.map { scorer.chance(learning.pairs[it]) }
            concordance(yes, no)
        }
    }

    /** Of the chances of the pairs said of the kind and of those said not, the share in order; none of one word. */
    private fun concordance(yes: List<Double>, no: List<Double>): Double? {
        if (yes.isEmpty() || no.isEmpty()) return null
        var sum = 0.0
        for (y in yes) for (n in no) sum += if (y > n) 1.0 else if (y == n) TIE else 0.0
        return sum / (yes.size * no.size)
    }

    /** The standard error of the mean of the [values]. */
    fun standardError(values: List<Double>): Double {
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / (values.size - 1)
        return sqrt(variance / values.size)
    }
}

/** The comparison as the page of the models shows it: every plugin's concordance of the pairs held out. */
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
