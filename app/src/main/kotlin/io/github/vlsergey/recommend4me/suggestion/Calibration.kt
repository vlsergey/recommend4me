package io.github.vlsergey.recommend4me.suggestion

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.exp
import kotlin.math.ln

/**
 * One answer of the user on a value of a work, with the score a model that had not seen it gave the value, and whether
 * the site gives the work the value or its line names it ([SuggestionTask.examples]).
 */
class Answered(val value: String, val score: Float, val yes: Boolean, val named: Boolean = false)

/**
 * THE CHANCES OF A FACET'S VALUES MADE TRUE TO THE USER'S ANSWERS (user, 2026-11-17), whatever suggester scored them:
 * of a score, the share of the values so scored the user says the work has.
 * - THE FACET'S CURVE ([ChanceCurve]): of every answer, the score against yes or no made monotone.
 * - THE FACET'S START ([start]): over the curve, on the scale of the log-odds, the facet's shift and its weight of the
 *   site's giving the work the value or its line naming it ([Answered.named]) — the site's word is the first thing a
 *   chance is of, the score ordering the values alike named or not (#152): of a work of a fandom no answer was of,
 *   whose score of a universe fell between the answered ones, the curve gave a universe the site does not name 0.64,
 *   though every answer on a universe not named was no; and a curve of the values named alone, of answers all yes, gave
 *   a tag the site names on a work where the model scores it low as much as the likeliest.
 * - EVERY VALUE'S OWN ([own]): of its answers alone, on the scale of the log-odds, its slope and shift over the start
 *   and its weight of the site's naming it, drawn to the start by a penalty of its own ([ValueCalibrations]): a value
 *   of no answer is the start, of answers its own. Nothing of another value's answers moves it.
 * - THE CUTOFF ([threshold]): a value is likely of a chance at or above it — rather shown wrongly than hidden (user,
 *   2026-11-17): of every work's values not given by the site nor the user, the highest at which the values expected
 *   wrongly shown — the sum of one less the chance of those at or above it — are not fewer than those expected wrongly
 *   hidden — the sum of the chances of those under it ([OpenChances.balanced]); worked out of every pass of the facet's
 *   model over every work, one half till the first. Not of the answers' words: the user answers the values offered, the
 *   doubtful, mostly no — a cutoff of them hides nearly all.
 */
class Calibration(
    private val curve: ChanceCurve,
    private val start: Shift,
    private val own: Map<String, Shift>,
    val threshold: Double,
    /** How many answers it was learnt of. */
    val answers: Int,
    /**
     * The lowest score answered: under it the answers tell nothing — a value is not likely by them, and its chance is
     * no higher than the suggester's own ([chance]).
     */
    val lowest: Float,
) {
    /**
     * Over log-odds `x`, on the scale of the log-odds: `slope·x + shift`, and [named] more of a value the site gives
     * the work or its line names.
     */
    class Shift(val slope: Double, val shift: Double, val named: Double) {
        /** Of the log-odds [x], [named] or not. */
        fun of(x: Double, named: Boolean): Double = slope * x + shift + if (named) this.named else 0.0

        /** The log-odds `x` of which a value not named comes to [z]. */
        fun inverse(z: Double): Double = (z - shift) / slope
    }

    /** The log-odds of the start of the score [score], [named] or not. */
    private fun started(score: Float, named: Boolean): Double = start.of(logit(curve.at(score)), named)

    /** The chance of the value [value] scored [score], [named] by the site or not. */
    fun chance(value: String, score: Float, named: Boolean): Double {
        val z = started(score, named)
        return sigmoid(own[value]?.of(z, named) ?: z)
    }

    /** Whether the value [value] scored [score], [named] or not, is likely: its chance at the [threshold] or above. */
    fun likely(value: String, score: Float, named: Boolean): Boolean =
        score >= lowest && chance(value, score, named) >= threshold

    /**
     * The chance of the value [value] scored [score], [named] or not, of a score under the [lowest] answered no higher
     * than the suggester's own chance of it, [own]: the answers tell nothing there.
     */
    fun chance(value: String, score: Float, named: Boolean, own: Double): Double =
        chance(value, score, named).let { if (score >= lowest) it else minOf(it, own) }

    /**
     * The score above which the value [value] is likely, for a suggester's choosing
     * ([io.github.vlsergey.recommend4me.suggestion.SuggestionScores.shown]) of the values a work is not told of — none
     * named by the site: the lowest of the curve's chance the value needs, -∞ when every score is likely, +∞ when none
     * is.
     */
    fun cutoff(value: String): Float {
        val z = own[value]?.inverse(logit(threshold)) ?: logit(threshold)
        return maxOf(curve.scoreOf(sigmoid(start.inverse(z))), Math.nextDown(lowest))
    }

    /** The same with the cutoff [threshold]. */
    fun withThreshold(threshold: Double) = Calibration(curve, start, own, threshold, answers, lowest)

    fun pack(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(VERSION)
            out.writeInt(answers)
            out.writeFloat(lowest)
            out.writeDouble(threshold)
            curve.write(out)
            write(out, start)
            out.writeInt(own.size)
            own.forEach { (value, s) ->
                out.writeUTF(value)
                write(out, s)
            }
        }
        return bytes.toByteArray()
    }

    private fun write(out: DataOutputStream, s: Shift) {
        out.writeDouble(s.slope)
        out.writeDouble(s.shift)
        out.writeDouble(s.named)
    }

    companion object {
        /**
         * 3 — every calibration of 1 or 2 read as none: of the answers it was learnt of most were no word of the user's
         * (aff's universes 44 912 of 439 works, every universe a no of a work said to have none), the cutoffs at the
         * very top or bottom; 4 — every one kept read as none: under the lowest score answered every value came out
         * likely; 5 — of the noes of a work all named; 6 — the lowest score answered kept; 7 — every one kept read as
         * none: a value's shift of answers all of one word was unbounded, and so the spread of the values (a value's
         * own estimate by Firth's since), a curve of one stretch kept; 8 — the curves of the values named and of the
         * rest apart, every value's own of its answers alone, its weight of the site's naming it with it
         * ([ValueCalibrations]); 9 — one curve again, the facet's start over it with its weight of the site's naming a
         * value: of answers on the values named all yes their curve was flat, the score telling nothing of them; of
         * version 8 some values' own came to 1e300 or NaN.
         */
        private const val VERSION = 9

        /** The chance of a facet learnt of no answer: one half, as a suggester's own. */
        private const val NONE_LEARNT = 0.5

        /** A calibration of [pack]; null of bytes of another version. */
        fun unpack(bytes: ByteArray): Calibration? =
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                if (input.readInt() != VERSION) return null
                val answers = input.readInt()
                val lowest = input.readFloat()
                val threshold = input.readDouble()
                val curve = ChanceCurve.read(input)
                val start = read(input)
                val own = HashMap<String, Shift>()
                repeat(input.readInt()) { own[input.readUTF()] = read(input) }
                Calibration(curve, start, own, threshold, answers, lowest)
            }

        private fun read(input: DataInputStream) = Shift(input.readDouble(), input.readDouble(), input.readDouble())

        /**
         * Learnt of the [answered]: null of none, or of answers all of one word, or of a curve of one stretch — every
         * score as likely, the curve flat, and every value would be given: what tells a likely value from an unlikely
         * one is learnt of both, and of a higher score than a lower.
         */
        fun fit(answered: List<Answered>, threshold: Double = NONE_LEARNT): Calibration? {
            val curve = ChanceCurve.of(answered)
            // Of a curve of one stretch every score as likely, as of answers all of one word: its cutoff its one
            // chance, every value likely (2026-11-19: ao3's tags, 187 answers, every work given the most)
            if (curve.stretches < 2 || answered.none { it.yes } || answered.all { it.yes }) return null
            val x = { a: Answered -> logit(curve.at(a.score)) }
            val start = ValueCalibrations.start(answered, x)
            val own = ValueCalibrations.of(answered) { a -> start.of(x(a), a.named) }
            return Calibration(curve, start, own, threshold, answered.size, answered.minOf { it.score })
        }

        fun logit(p: Double): Double = ln(p / (1 - p))

        fun sigmoid(x: Double): Double = 1 / (1 + exp(-x))
    }
}

/**
 * A CURVE OF A FACET'S CHANCES BY THE SCORE ([FacetCurve]): its stretches' mean [scores] and their [chances],
 * ascending; between two the line, beyond the ends the end; of none, one half.
 */
class ChanceCurve(private val scores: FloatArray, private val chances: FloatArray) {
    /** How many stretches. */
    val stretches: Int
        get() = scores.size

    /** The chance of the [score]. */
    fun at(score: Float): Double =
        when {
            scores.isEmpty() -> NONE_LEARNT
            score <= scores.first() -> chances.first().toDouble()
            score >= scores.last() -> chances.last().toDouble()
            else -> {
                val k = (1 until scores.size).first { scores[it] >= score }
                val (s0, s1) = scores[k - 1] to scores[k]
                val (c0, c1) = chances[k - 1] to chances[k]
                if (s1 == s0) c1.toDouble() else c0 + (c1 - c0) * ((score - s0) / (s1 - s0)).toDouble()
            }
        }

    /** The score above which the chance is [needed] or more: -∞ when every score's is, +∞ when none is. */
    fun scoreOf(needed: Double): Float =
        when {
            chances.isEmpty() -> Float.NEGATIVE_INFINITY
            needed <= chances.first() -> Float.NEGATIVE_INFINITY
            needed > chances.last() -> Float.POSITIVE_INFINITY
            else -> {
                val k = (1 until chances.size).first { chances[it] >= needed }
                val (c0, c1) = chances[k - 1] to chances[k]
                val (s0, s1) = scores[k - 1] to scores[k]
                // Just under the score of the chance needed: a score above it is likely
                (if (c1 == c0) s1 else s0 + (s1 - s0) * ((needed - c0) / (c1 - c0)).toFloat()).let { Math.nextDown(it) }
            }
        }

    fun write(out: DataOutputStream) {
        out.writeInt(scores.size)
        scores.indices.forEach {
            out.writeFloat(scores[it])
            out.writeFloat(chances[it])
        }
    }

    companion object {
        /** The chance of a curve of no answer: one half, as a suggester's own. */
        private const val NONE_LEARNT = 0.5

        /** The curve of the [answered] ([FacetCurve]). */
        fun of(answered: List<Answered>): ChanceCurve = FacetCurve.of(answered).let { (s, c) -> ChanceCurve(s, c) }

        fun read(input: DataInputStream): ChanceCurve {
            val n = input.readInt()
            val scores = FloatArray(n)
            val chances = FloatArray(n)
            repeat(n) {
                scores[it] = input.readFloat()
                chances[it] = input.readFloat()
            }
            return ChanceCurve(scores, chances)
        }
    }
}
