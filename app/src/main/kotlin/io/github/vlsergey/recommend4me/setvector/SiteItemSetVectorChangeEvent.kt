package io.github.vlsergey.recommend4me.setvector

/**
 * The set vectors of these items of a source came out other: dated so in the index of the list, whose stages read them
 * ([io.github.vlsergey.recommend4me.worklist.WorkDatum.SET_VECTORS]); the model may want to learn them.
 */
data class SiteItemSetVectorChangeEvent(val source: String, val ids: List<Long>)
