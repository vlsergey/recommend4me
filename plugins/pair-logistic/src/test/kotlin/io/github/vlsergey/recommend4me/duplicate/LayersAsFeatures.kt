package io.github.vlsergey.recommend4me.duplicate

/**
 * THE PAIRS OF WORKS OF THE TESTS BY THEIR LAYERS, as the application gives them to a model: made features of the
 * layout of their own facets and sites ([WorkPairs.layoutOf]).
 */

/** The chance of the pair of the [layers] by the model. */
internal fun FittedPairModel.chance(layers: PairLayers): Double {
    val laid = WorkPairs.layoutOf(listOf(layers))
    return scorer(laid.layout).chance(laid.features(layers))
}

/** The model of the [pairs] by the user's word on each ([said]). */
internal fun Logistic.Companion.fit(pairs: List<PairLayers>, said: List<Boolean?>): Logistic? {
    val laid = WorkPairs.layoutOf(pairs)
    return fit(laid.layout, pairs.map(laid::features), said)
}

/** The rows of the [pairs] as the fitting reads them. */
internal fun PairRows.Companion.of(pairs: List<PairLayers>): PairRows {
    val laid = WorkPairs.layoutOf(pairs)
    return of(laid.layout, pairs.map(laid::features))
}
