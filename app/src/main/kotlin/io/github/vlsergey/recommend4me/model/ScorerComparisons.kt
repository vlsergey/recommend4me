package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.api.model.ScorerComparison as ApiScorerComparison
import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.comparison.KeptComparisons
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ScorerComparisons::class.java)

/** Where a scorer's measuring stands. */
enum class MeasuringState {
    WAITING,
    MEASURING,
    DONE,
    FAILED,
}

/**
 * One scorer in a comparison: its state, and its result once measured. Its title is the interface's word
 * "<scorer>:title".
 */
class ScorerMeasure(val scorer: String) {
    @Volatile var state = MeasuringState.WAITING
    @Volatile var chosen: RankingResult? = null
    @Volatile var candidates: List<RankingResult> = emptyList()
    @Volatile var error: String? = null
    @Volatile var millis: Long? = null
}

/** A comparison of every scorer of a type on its grades — or its marks of interest: under way until [finishedAt]. */
class ScorerComparison(val startedAt: Instant, val scorers: List<ScorerMeasure>) {
    @Volatile var grades = 0
    @Volatile var finishedAt: Instant? = null
}

/**
 * EVERY SCORER CROSS-VALIDATED ON THE CURRENT GRADES, IN THE BACKGROUND: the scorers one after another, each one's
 * result there as soon as it is measured — a comparison of five scorers takes a minute, and the user sees the first
 * ones while the rest are measured. The comparison of every type last started is kept as the page shows it
 * ([KeptComparisons]). A comparison under way is not started again.
 */
@Component
class ScorerComparisons(
    private val measures: InputMeasures,
    private val plugins: Plugins,
    private val tasks: Tasks,
    private val kept: KeptComparisons,
) {
    // A comparison the last run of the application left under way: begun anew by the queue at its start
    init {
        listOf(false, true).forEach { interest ->
            tasks.resumption.resumes(kindOf(interest)) { left, _ -> left.work.type?.let { start(it, interest) } }
        }
    }

    /** The comparison last started of the type's model of grades — of its model of [interest]. */
    fun of(typeId: String, interest: Boolean): ApiScorerComparison? =
        kept.shown(workOf(typeId, interest), ApiScorerComparison::class.java)

    /** The comparison of the type's model of grades — of [interest] — begun, unless one is under way. */
    @Synchronized
    fun start(typeId: String, interest: Boolean): ApiScorerComparison {
        val work = workOf(typeId, interest)
        if (kept.underWay(work))
            of(typeId, interest)?.let {
                return it
            }
        val comparison = ScorerComparison(Instant.now(), plugins.scorers.map { ScorerMeasure(it.id) })
        kept.keep(work, comparison.toApi())
        tasks.plan(work, null, "asked", priority = TaskPriority.ASKED) { run(work, interest, comparison) }
        return comparison.toApi()
    }

    private fun kindOf(interest: Boolean) =
        if (interest) WholeKind.COMPARE_INTEREST_SCORERS else WholeKind.COMPARE_GRADE_SCORERS

    private fun workOf(typeId: String, interest: Boolean) = Task(kindOf(interest), type = typeId)

    private fun keyOf(typeId: String, interest: Boolean) = if (interest) "$typeId/interest" else typeId

    private fun run(work: Task<WholeKind>, interest: Boolean, comparison: ScorerComparison) {
        val typeId = work.type!!
        // The boundary of the comparison's thread: whatever stops it fails the scorers not measured yet, and the
        // comparison is finished all the same
        @Suppress("TooGenericExceptionCaught")
        try {
            val input = measures.measuringInput(typeId, interest)
            if (input == null) {
                comparison.scorers.forEach { it.state = MeasuringState.DONE }
                return
            }
            comparison.grades = input.grades
            val progress =
                LoggedProgress(
                    log,
                    "${keyOf(typeId, interest)}: the scorers compared",
                    comparison.scorers.size.toLong(),
                )
            // Every measure of a scorer installed: the plugins are those of the application's start
            comparison.scorers.forEach { measure ->
                val scorer = plugins.scorers.first { it.id == measure.scorer }
                measure.state = MeasuringState.MEASURING
                val started = System.currentTimeMillis()
                // A scorer is a plugin: whatever its fitting throws fails its own measure, the others are measured
                @Suppress("TooGenericExceptionCaught")
                try {
                    val candidates = CrossValidation.measureAll(input.task, scorer, input.xFor)
                    measure.candidates = candidates.map { it.result() }
                    measure.chosen = CrossValidation.choose(candidates)?.result()
                    measure.state = MeasuringState.DONE
                } catch (e: Exception) {
                    log.warn("{}: the scorer {} could not be measured", typeId, scorer.id, e)
                    measure.error = e.message ?: e.javaClass.simpleName
                    measure.state = MeasuringState.FAILED
                }
                measure.millis = System.currentTimeMillis() - started
                log.info(
                    "{}: {} measured on {} grades in {} ms: {}",
                    typeId,
                    scorer.id,
                    input.grades,
                    measure.millis,
                    measure.chosen?.metrics?.concordance,
                )
                kept.keep(work, comparison.toApi())
                progress.advance()
            }
            progress.endedIfLong()
        } catch (e: Exception) {
            log.warn("{}: the scorers could not be compared", typeId, e)
            comparison.scorers
                .filter { it.state != MeasuringState.DONE }
                .forEach {
                    it.error = e.message ?: e.javaClass.simpleName
                    it.state = MeasuringState.FAILED
                }
        } finally {
            comparison.finishedAt = Instant.now()
            kept.keep(work, comparison.toApi())
        }
    }
}
