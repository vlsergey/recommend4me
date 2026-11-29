package io.github.vlsergey.recommend4me.series

/**
 * The [works] of the content type [type] are of another normalized series now, or of none ([SeriesBinding]): joined
 * into a series by a third work, two series of the sites made one, put in a series of the user's or taken out of it.
 */
data class WorkSeriesChangeEvent(val type: String, val works: List<Long>)
