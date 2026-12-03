package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.database.StoredAsJson
import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.model.Calibration
import io.github.vlsergey.recommend4me.model.CrossValidation
import io.github.vlsergey.recommend4me.model.RankingCandidate
import io.github.vlsergey.recommend4me.scorer.FittedScorer
import io.github.vlsergey.recommend4me.scorer.RankingTask
import io.github.vlsergey.recommend4me.scorer.Scorer
import java.nio.ByteBuffer
import kotlin.math.ln
import kotlin.random.Random
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

/**
 * What a scorer's model of pairs is, beside the scorer's own bytes: the features it learnt by their names, in the order
 * of its columns ([names]); the parameter the folds chose; the mean and the spread of its scores of the pairs it learnt
 * of, a score standardised by them; the [calibration] of the standardised score into a chance; the concordance of the
 * pairs held out and its standard error; how many pairs answered are of the kind ([yes]) and not ([no]).
 */
@StoredAsJson
data class ScoredPairsMeta(
    val names: List<String>,
    val parameter: Double,
    val mean: Double,
    val sd: Double,
    val calibration: Calibration,
    val concordance: Double,
    val concordanceSe: Double,
    val yes: Int,
    val no: Int,
)

/**
 * A MODEL OF PAIRS BY A SCORER (owner, 2026-11-30: the pairs told by the same models as the grades and interest are —
 * logistic, boosting, kernels, neighbours —, of whatever features a kind of pairs gives): the scorer [scorer] learns to
 * put the pairs the user said are of the kind above those said not, on their features, its parameter chosen by the
 * folds of the pairs answered as the model of interest's is ([CrossValidation]); its score made a chance by Platt's
 * scaling of the scores of the folds held out — the chance of a pair like those answered (owner, 2026-11-30: "the
 * calibration by the answers only"). The pairs not answered teach it nothing. Of many answers it learns of [MOST] at
 * most — every one said of the kind it can, half of them at least, the rest of those said not, dealt by a seed of their
 * own —, and its calibration is of the answers all the same: the odds it learnt shifted by how much more of either word
 * there is than it saw (a scorer of a kernel holds a matrix of the rows by the rows; every scorer, the pairs of rows of
 * different words: of the 43 000 pairs of works answered, gigabytes).
 */
class ScoredPairs(private val scorer: String, val meta: ScoredPairsMeta, private val fitted: FittedScorer) {
    /**
     * The chances of the [pairs] of the [layout]: their features laid out as the model learnt them, by their names — a
     * feature the model never saw left out, one the layout has not nought —, scored [CHUNK] at a time.
     */
    fun chances(layout: PairLayout, pairs: List<PairFeatures>): DoubleArray {
        val at = IntArray(meta.names.size) { layout.places[meta.names[it]] ?: -1 }
        val out = DoubleArray(pairs.size)
        for (from in pairs.indices step CHUNK) {
            val until = minOf(pairs.size, from + CHUNK)
            val scores = fitted.scores(matrix(pairs.subList(from, until), at))
            for (k in from until until) out[k] = meta.calibration.chance((scores[k - from] - meta.mean) / meta.sd)
        }
        return out
    }

    /** The meta's length, the meta as JSON, then the scorer's own bytes: what [unpack] reads. */
    fun pack(json: JsonMapper): ByteArray {
        val head = json.writeValueAsBytes(meta)
        val own = fitted.pack()
        return ByteBuffer.allocate(Int.SIZE_BYTES + head.size + own.size).putInt(head.size).put(head).put(own).array()
    }

    companion object {
        /** The pairs scored at a time: the matrix of a chunk of a few megabytes. */
        private const val CHUNK = 65_536

        /** The pairs answered a scorer learns of at most. */
        const val MOST = 4000

        /** The words on a pair as the scorer's grades, the folds dealing both alike: of the kind above not. */
        private const val YES = 2
        private const val NO = 1

        /** The features of the [pairs], the [at]-th of each a column of the matrix — none, nought. */
        private fun matrix(pairs: List<PairFeatures>, at: IntArray): Matrix {
            val m = Matrix(pairs.size, at.size)
            val row = FloatArray(at.size)
            pairs.forEachIndexed { i, p ->
                for (c in at.indices) row[c] = if (at[c] < 0) 0f else p.values[at[c]]
                m.held.put(row, 0, m.row(i), at.size)
            }
            return m
        }

        /**
         * The pairs answered of the [learning] a scorer learns of, as its task — one work a pair, never two rows of one
         * —, each pair's word, and the log of how many times more the odds of the kind are among all the answers than
         * among those learnt of.
         */
        private fun task(learning: PairLearning): Learnt? {
            val answered = learning.said.indices.filter { learning.said[it] != null }
            if (answered.isEmpty()) return null
            val random = Random(SEED)
            val (allYes, allNo) = answered.partition { learning.said[it] == true }
            val yes = allYes.shuffled(random).take(maxOf(MOST / 2, MOST - allNo.size))
            val no = allNo.shuffled(random).take(MOST - yes.size)
            val rows = yes + no
            val x = matrix(rows.map { learning.pairs[it] }, IntArray(learning.layout.size) { it })
            val ids = LongArray(rows.size) { it.toLong() }
            val grades = IntArray(rows.size) { if (it < yes.size) YES else NO }
            val shift =
                if (yes.isEmpty() || no.isEmpty()) 0.0
                else ln(allYes.size.toDouble() / yes.size) - ln(allNo.size.toDouble() / no.size)
            return Learnt(
                RankingTask(x, grades, ids, ids),
                BooleanArray(rows.size) { it < yes.size },
                shift,
                allYes.size,
                allNo.size,
            )
        }

        /** The task a scorer learns of, the word on each of its rows, and the shift of its odds to all the answers. */
        private class Learnt(
            val task: RankingTask,
            val yes: BooleanArray,
            val shift: Double,
            val allYes: Int,
            val allNo: Int,
        )

        /** The seed the answers learnt of are dealt by: the same pairs every time the answers are the same. */
        private const val SEED = 0

        /** Every parameter of the [scorer] measured on the folds of the pairs answered of the [learning]. */
        fun measure(scorer: Scorer, learning: PairLearning): List<RankingCandidate> =
            task(learning)?.let { CrossValidation.measureAll(it.task, scorer) }.orEmpty()

        /**
         * The [scorer]'s model of the pairs answered of the [learning]: the parameter the folds choose, the scorer
         * fitted on every pair answered with it, its scores made chances by those of the folds. None while there are
         * too few pairs for folds, or of one word alone.
         */
        fun fit(scorer: Scorer, learning: PairLearning): ScoredPairs? {
            val learnt = task(learning) ?: return null
            val chosen = CrossValidation.choose(CrossValidation.measureAll(learnt.task, scorer))
            val calibration =
                chosen
                    ?.let { Calibration.fit(it.scores, learnt.yes) }
                    ?.let { it.copy(intercept = it.intercept + learnt.shift) }
            return if (chosen == null || calibration == null) null
            else fitted(scorer, learning, learnt, chosen, calibration)
        }

        /** The [scorer] fitted on every pair [learnt] with the parameter [chosen], its scores made chances so. */
        private fun fitted(
            scorer: Scorer,
            learning: PairLearning,
            learnt: Learnt,
            chosen: RankingCandidate,
            calibration: Calibration,
        ): ScoredPairs {
            val task = learnt.task
            val fitted = scorer.fit(task, task.grades.indices.toList().toIntArray(), chosen.parameter)
            val (mean, sd) = CrossValidation.standardisation(fitted.scores(task.x).map { it.toDouble() })
            val meta =
                ScoredPairsMeta(
                    learning.layout.names,
                    chosen.parameter,
                    mean,
                    sd,
                    calibration,
                    chosen.metrics.concordance,
                    chosen.metrics.concordanceSe,
                    learnt.allYes,
                    learnt.allNo,
                )
            return ScoredPairs(scorer.id, meta, fitted)
        }

        /** The model [pack] wrote, by the [scorer] that made it; none of bytes it cannot read. */
        fun unpack(scorer: Scorer, bytes: ByteArray, json: JsonMapper): ScoredPairs? = runCatching {
            val buffer = ByteBuffer.wrap(bytes)
            val head = ByteArray(buffer.getInt()).also(buffer::get)
            val own = ByteArray(buffer.remaining()).also(buffer::get)
            ScoredPairs(scorer.id, json.readValue<ScoredPairsMeta>(head), scorer.unpack(own))
        }
            .getOrNull()
    }
}
