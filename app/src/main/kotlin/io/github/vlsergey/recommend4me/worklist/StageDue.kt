package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import org.jooq.Condition
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * THE ITEMS A SWEEP OF A STAGE IS TO DO ([StageSweeps]): of every source, those with a date of what the stage reads
 * ([WorkStage.reads]) past its mark and up to the sweep's horizon — every one of a mark at nought — not done by the
 * sweep yet. Ranges of the dates of the items' rows, no item compared with another.
 *
 * The ranges are a table of their own, a row a source, joined to the items by their source ([items]), the dates of an
 * item held against those of its source's row ([condition]): a condition of every source apart, an alternative a
 * source, took DuckDB 9 ms to plan of the 17 sources of the tests' books and their 5 dates, joined 3 ms (2026-12-07:
 * the sweeps' statements were a sixth of the tests' time).
 */
class StageDue
private constructor(
    /** The items with the range of their source beside them: of the sweep's sources alone. */
    val items: Table<*>,
    /** Of an item of [items], whether the sweep is to do it. */
    val condition: Condition,
    /**
     * The column of an item's row of the sweep of the stage that last did it ([WorkStage.column]): what it is taken by.
     */
    val done: Field<Long?>,
    /** Of every kind of data the stage reads, whether the item's changed in the range of its source. */
    val changed: Map<WorkDatum, Condition> = emptyMap(),
) {
    companion object {
        /** Every item, whatever is to be done of it: the order the [stage] takes the works in. */
        fun every(stage: WorkStage) = StageDue(ITEM, DSL.trueCondition(), stage.column)

        /** The items the [stage]'s sweep of the [scope] begun [began] is to do, of the [sources]. */
        fun of(
            index: ListIndex,
            stage: WorkStage,
            scope: WorkScope,
            sources: Collection<String>,
            began: Long,
        ): StageDue {
            val ranges = sources.mapNotNull { source ->
                val from = StageMarks.mark(index, stage, scope, source)
                val to = StageMarks.horizon(index, stage, scope, source) ?: return@mapNotNull null
                when {
                    from <= 0L -> DSL.row(DSL.`val`(source), DSL.`val`(null, SQLDataType.BIGINT), DSL.`val`(to))
                    from >= to -> null
                    else -> DSL.row(DSL.`val`(source), DSL.`val`(from), DSL.`val`(to))
                }
            }
            if (ranges.isEmpty()) return StageDue(ITEM, DSL.falseCondition(), stage.column)
            val range = DSL.values(*ranges.toTypedArray()).`as`(RANGE, SOURCE, AFTER, UP_TO)
            val after = range.field(AFTER, Long::class.java)!!
            val upTo = range.field(UP_TO, Long::class.java)!!
            // Of a source of a mark at nought, everything it reads is to be done
            val changed = stage.reads.associateWith { after.isNull.or(it.due.gt(after).and(it.due.le(upTo))) }
            return StageDue(
                ITEM.join(range).on(ITEM.SOURCE.eq(range.field(SOURCE, String::class.java))),
                DSL.or(changed.values).and(notDone(stage.column, began)),
                stage.column,
                changed,
            )
        }

        /** The items not done by the sweep begun [began] — an item done by it holds its beginning in [done]. */
        private fun notDone(done: Field<Long?>, began: Long): Condition = done.isNull.or(done.lt(began))

        /**
         * The table of the ranges of the sources, and its columns: a source, the mark — none of nought —, the horizon.
         */
        private const val RANGE = "stage_range"
        private const val SOURCE = "source"
        private const val AFTER = "after"
        private const val UP_TO = "up_to"
    }
}
