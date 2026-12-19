package io.github.vlsergey.recommend4me.database

import org.jooq.Condition
import org.jooq.Field

/**
 * A dense batch of ascending item ids takes one index range. Keep the holes out in SQL. Arbitrary, sparse or unordered
 * callers use the existing literal list, with the same membership.
 */
internal fun Field<Long?>.itemRange(ids: List<Long>): Condition {
    val orderedBounds = ids.size >= 2 && ids.first() >= 0 && ids.last() >= ids.first()
    val dense = orderedBounds && ids.last() - ids.first() <= ids.size.toLong() - 1 + MAX_HOLES
    if (!dense || (1 until ids.size).any { ids[it] <= ids[it - 1] }) return oneOf(ids)
    val missing = ArrayList<Long>()
    for (i in 1 until ids.size) {
        for (hole in ids[i - 1] + 1 until ids[i]) missing += hole
    }
    val span = between(ids.first(), ids.last())
    return if (missing.isEmpty()) span else span.and(oneOf(missing).not())
}

private const val MAX_HOLES = 32
