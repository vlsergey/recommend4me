package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import java.time.Instant
import org.jooq.Condition
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * THE ITEMS A STAGE IS TO DO ([StagePortions]): those it never did, or did before the date its source requires
 * ([StagePortions.require]), or before a kind of their own data it reads changed ([WorkStage.reads]) — two columns of
 * one row compared, no item with another. And of a stage waiting for others ([WorkStage.after]), only the items those
 * have nothing to do of — what they make of an item is made before the stage reads it —, or never did.
 *
 * The dates the sources require are a table of their own, a row a source, joined to the items by their source
 * ([items]): a condition of every source apart, an alternative a source, took DuckDB 9 ms to plan of the 17 sources of
 * the tests' books, joined 3 ms (2026-12-07).
 */
class StageDue
private constructor(
    /** The items with the dates their source requires beside them: of the stage's sources alone. */
    val items: Table<*>,
    /** Of an item of [items], whether the stage is to do it. */
    val condition: Condition,
    /** The column of an item's row of when the stage last did it ([WorkStage.column]): what it is taken by. */
    val done: Field<Instant?>,
    /** Of every kind of data the stage reads, whether the item's changed since the stage did it. */
    val changed: Map<WorkDatum, Condition> = emptyMap(),
    /** Includes items still waiting for an earlier stage. */
    private val outstanding: Condition = condition,
) {
    /** A partial result must not stand for the whole catalogue while some items cannot yet be taken. */
    fun hasOutstanding(index: ListIndex): Boolean = index.written { it.fetchExists(items, outstanding) }

    companion object {
        /** Every item, whatever is to be done of it: the order the [stage] takes the works in. */
        fun every(stage: WorkStage) = StageDue(ITEM, DSL.trueCondition(), stage.column)

        /** The items the [stage] is to do, of the [sources]. */
        fun of(
            index: ListIndex,
            stage: WorkStage,
            sources: Collection<String>,
            onlyRequired: Boolean = false,
        ): StageDue {
            if (sources.isEmpty()) return StageDue(ITEM, DSL.falseCondition(), stage.column)
            val stages = listOf(stage) + stage.after
            val rows = sources.map { source ->
                DSL.row(
                    listOf(DSL.`val`(source)) +
                        stages.map {
                            DSL.`val`(index.stages.since(requiredKey(it, source)) ?: Instant.EPOCH, SQLDataType.INSTANT)
                        }
                )
            }
            val names = listOf(SOURCE) + stages.indices.map { "$REQUIRED$it" }
            val dates = DSL.values(*rows.toTypedArray()).`as`(DATES, *names.toTypedArray())
            @Suppress("UNCHECKED_CAST")
            val required = stages.indices.map { dates.field("$REQUIRED$it") as Field<Instant?> }
            // A descending pass covers a model replacement once. Later edits belong to the chronological task.
            val changed = if (onlyRequired) emptyMap() else stage.reads.associateWith { changedSince(it, stage.column) }
            val before = stage.column.lt(required[0])
            val first = if (stage.needsInput) DSL.falseCondition() else stage.column.isNull
            val own = if (onlyRequired) first.or(before) else first.or(before).or(DSL.or(changed.values))
            val waited = stage.after.mapIndexed { i, before -> settled(before, required[i + 1]) }
            return StageDue(
                ITEM.join(dates).on(ITEM.SOURCE.eq(dates.field(SOURCE, String::class.java))),
                DSL.and(listOf(own) + waited),
                stage.column,
                changed,
                own,
            )
        }

        /** The key the date the [source] requires the [stage] done after is kept by among the index's dates. */
        fun requiredKey(stage: WorkStage, source: String) = "required:${stage.name}:$source"

        /** A missing date cannot by itself require a first read of this input. */
        private fun changedSince(datum: WorkDatum, done: Field<Instant?>): Condition =
            datum.due.isNotNull.and(done.isNull.or(datum.due.gt(done)))

        /**
         * Whether the [stage] has nothing to do of an item: done after the date its source [required] and after its own
         * data it reads changed — or never done: a stage a source has nothing of (the fields of a site of no model of
         * them) never does its works, and holds back none of them.
         */
        private fun settled(stage: WorkStage, required: Field<Instant?>): Condition =
            stage.column.isNull.or(
                stage.column.ge(required).and(DSL.and(stage.reads.map { it.due.isNull.or(it.due.le(stage.column)) }))
            )

        /** The table of the dates the sources require, and its columns: a source, a date of every stage. */
        private const val DATES = "stage_required"
        private const val SOURCE = "source"
        private const val REQUIRED = "required"
    }
}
