package io.github.vlsergey.recommend4me.suggestion

import kotlin.math.abs
import kotlin.math.pow

/**
 * THE TWO PENALTIES OF ONE MODEL OF THE BILINEAR SUGGESTER ([Bilinear]), each a power of ten: on the weights the values
 * share — A of the items' features, B of the values' names and groups, the weight of the site's example — ([shared]),
 * and on every value's own — its coordinates E and its bias — ([own]).
 *
 * APART, EACH CHOSEN BY WHAT IT HOLDS OUT (owner, 2026-12-03, of the tag "W" offered at 0.66 though the user said no to
 * it six times and yes never): the shared weights learn from every answer, a value's own from that value's answers
 * alone — of ficbook's tags 4371 answers, six of "W". One penalty of both was too weak for the first or too strong for
 * the second: at λ = 10, the strongest of before, chosen for the shared, every value's bias was held at nought, every
 * tag offered at the share of yes among all the answers, 0.64; with no penalty on the biases at all, ficbook's held-out
 * loss fell 0.513 → 0.351, but aff's, of nine works, its values answered on once or twice, rose 1.38 → 2.22.
 */
internal data class Penalty(val shared: Int, val own: Int) {
    /** The penalty on the weights the values share, as the loss takes it. */
    val sharedLambda: Double
        get() = TEN.pow(shared)

    /** The penalty on every value's own weights, as the loss takes it. */
    val ownLambda: Double
        get() = TEN.pow(own)

    /** Whether the loss can take both in single precision: a power of ten beyond the float's range is no penalty. */
    val representable: Boolean
        get() = listOf(sharedLambda, ownLambda).all { it.toFloat().let { f -> f > 0f && f.isFinite() } }

    /** The penalty [step]s of ten on from this one: [Step.shared] times the shared one, [Step.own] times the own. */
    operator fun plus(step: Step) = Penalty(shared + step.shared, own + step.own)

    operator fun minus(step: Step) = Penalty(shared - step.shared, own - step.own)

    /** How many steps of ten it is from [other], both penalties counted. */
    fun distance(other: Penalty) = abs(shared - other.shared) + abs(own - other.own)

    /** As the log tells it. */
    override fun toString() = "λ=$sharedLambda, λᵥ=$ownLambda"

    /** A step of the penalties: by how many powers of ten each moves. */
    data class Step(val shared: Int, val own: Int)

    private companion object {
        const val TEN = 10.0
    }
}
