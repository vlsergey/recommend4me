package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.Field

/** A batch and the previous score at which the next batch starts, read before any predictions are written. */
internal class RankedPortion(val taken: TakenPortion, val next: String?)

/**
 * The grade and interest passes share the chronological stage's completion date. A score is an inclusive upper bound.
 * Equal scores can fill many batches. Each commit removes the completed rows from all three selections, even when their
 * new scores fall below the anchor. Only the chronological task takes works with no previous score.
 */
internal enum class PredictionOrder(private val score: Field<Double?>, secondary: Field<Double?>) {
    GRADE(ITEM.PREDICTION, ITEM.INTEREST),
    INTEREST(ITEM.MODEL_INTEREST, ITEM.PREDICTION);

    private val order = ListQuery.predictions(score, secondary)

    fun next(index: ListIndex, sources: Collection<String>, limit: Int, anchor: String?): RankedPortion {
        val at = Instant.now()
        val due = StageDue.of(index, WorkStage.WORK_PREDICTING, sources, onlyRequired = true)
        val bound = anchor?.toDouble()?.let { score.le(it) } ?: score.isNotNull
        val rows = index.written { db ->
            db.select(ITEM.ITEM_KEY, score, due.done)
                .from(due.items)
                .where(due.condition, score.ge(0.0), bound)
                .orderBy(order)
                .limit(limit + 1)
                .fetch()
        }
        val works = rows.take(limit).map { TakenWork(ItemKey.parse(it.value1()!!), emptySet(), it.value3()) }
        val more = rows.size > limit
        val next = if (more) rows[limit - 1].value2()!!.toString() else null
        return RankedPortion(TakenPortion(works, at, more, chronological = false), next)
    }
}
