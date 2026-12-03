package io.github.vlsergey.recommend4me.suggestion

/**
 * The penalties of the models of a fitting side by side ([Ensemble]), as the loss takes them ([Penalty]): of model q
 * its penalty on the weights the values share ([shared]) and on every value's own ([own]). Set anew in place as a
 * search goes from one penalty to another ([WholeSearch]).
 */
internal class Penalties(val shared: FloatArray, val own: FloatArray) {
    init {
        require(shared.size == own.size) { "${shared.size} shared penalties, ${own.size} own" }
    }

    /** How many models. */
    val size: Int
        get() = shared.size

    /** Model [q]'s set to [penalty]. */
    operator fun set(q: Int, penalty: Penalty) {
        shared[q] = penalty.sharedLambda.toFloat()
        own[q] = penalty.ownLambda.toFloat()
    }

    companion object {
        /** Of the models of [penalties] in their order. */
        fun of(penalties: List<Penalty>) =
            Penalties(FloatArray(penalties.size), FloatArray(penalties.size)).also { p ->
                penalties.forEachIndexed { q, penalty -> p[q] = penalty }
            }
    }
}
