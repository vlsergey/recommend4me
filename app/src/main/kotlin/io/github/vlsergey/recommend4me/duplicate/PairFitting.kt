package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(PairFitting::class.java)

/**
 * THE FITTING OF THE MODELS OF THE PAIRS on the user's answers, of the pairs kept as they are: a few seconds after the
 * last answer ([afterAnswer]), or at once when the user asks ([now]) — in the queue of the computations, ahead of the
 * background's works: the user asked for it, and the pairs are shown in its order as soon as it is kept. The one
 * fitting there is: a search is led by the models it keeps and fits none ([Duplicates]).
 */
@Component
class PairFitting(
    private val stores: Stores,
    private val tasks: Tasks,
    private val models: PairModels,
) {
    /** Whether the models of the type are to be fitted again, or being fitted: of the page of models. */
    fun isFitting(type: TypeStore) = tasks.due(work(type))

    // What the last run of the application left undone of it: planned again by the queue at its start
    init {
        tasks.resumption.resumes(WHAT) { left, reason ->
            left.work.type?.let(stores::type)?.let { later(it, 0, reason) }
        }
    }

    /** The models fitted again a few seconds after the last answer. */
    fun afterAnswer(type: TypeStore) = later(type, QUIET_SECONDS, "answer")

    /** The models fitted again now, as the user asked. */
    fun now(type: TypeStore) = later(type, 0, "asked")

    /**
     * The models fitted again [quiet] seconds from now, unless asked again meanwhile — then from that asking: first of
     * all when the user pressed for it, of the user's change after an answer (owner, 2026-11-19: "do I wait for
     * anything after marking the duplicates? I wait only if I pressed some buttons like 'find the duplicates anew'").
     */
    private fun later(type: TypeStore, quiet: Long, reason: String) =
        tasks.plan(
            work(type),
            Instant.now().plusSeconds(quiet),
            reason,
            priority = if (reason == "asked") TaskPriority.ASKED else TaskPriority.USER,
        ) {
            fitAnew(type)
        }

    private fun work(type: TypeStore) = Task(WHAT, type = type.id)

    /**
     * The models fitted anew on the pairs answered, by the words kept with them — those the user said since the search
     * among them ([DuplicateRepository.said]) —: the plugin's the next search is led by, and the chosen scorer's the
     * chances are told by ([ScoredPairs]); kept with when and how long it took — what the next search keeps and orders
     * its pairs by, and a page shows its pairs' chances by. None without a plugin.
     */
    private fun fitAnew(type: TypeStore) {
        val model = models.model(type.id) ?: return
        val started = System.currentTimeMillis()
        val answered = type.duplicates.reads.answered()
        val said = answered.associate { (c, word) -> c.pair to word }
        val fitted = PairModels.fit(model, answered.map { it.first }, said)
        // The chances told by the scorer chosen, of the same answers, each kind apart
        val scorer = models.workScorer(type.id)
        val (same, series) = PairModels.learning(answered.map { it.first }, said)
        val told = scorer?.let { s -> ToldPairs(ScoredPairs.fit(s, same), ScoredPairs.fit(s, series)) }
        val fit = System.currentTimeMillis() - started
        val answers = said.values.groupingBy { it.name }.eachCount()
        val kept = KeptTold(scorer?.id, told?.same?.let(models::pack), told?.series?.let(models::pack))
        type.duplicates.keepModels(
            model.id,
            fitted.same?.pack(),
            fitted.series?.pack(),
            Instant.now(),
            fit,
            answers,
            kept,
        )
        log.info(
            "{}: the models of the pairs fitted on {} pairs answered — {} said one work, {} one series, {} related " +
                "otherwise, {} different — in {} ms",
            type.id,
            answered.size,
            said.values.count { it == DuplicateAnswer.SAME },
            said.values.count { it == DuplicateAnswer.SERIES },
            said.values.count { it.related && it != DuplicateAnswer.SERIES },
            said.values.count { it == DuplicateAnswer.DIFFERENT },
            fit,
        )
    }

    private companion object {
        /** The quiet after the last answer before the models are fitted again. */
        const val QUIET_SECONDS = 3L

        /** The work of fitting the models of the pairs. */
        private val WHAT = WholeKind.FIT_DUPLICATE_MODEL
    }
}
