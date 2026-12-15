package io.github.vlsergey.recommend4me.series

/**
 * The [works] of the content type [type] are brought together into one normalized series ([SeriesBinding]): works of
 * series apart before, or of none — two series joined by a third work, two series of the sites made one, a work put in
 * a series of the user's. Works only taken apart are no join.
 */
data class WorkSeriesJoinEvent(val type: String, val works: List<Long>)
