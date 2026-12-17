package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.interest.Interest
import io.github.vlsergey.recommend4me.interest.WorkInterestChangeEvent
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.model.KeptModels
import io.github.vlsergey.recommend4me.rating.WorkGradeChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * A grade or mark given or taken back changes the order and filters of the list even while computations are paused.
 * Read the work's current marks when the writer is ours, so that two quick presses can run in either order.
 * [ListIndexEvents] still dates the work for the stages, for items yet to be indexed and for recovery after a stop.
 */
@Component
internal class ListUserMarks(
    private val background: Background,
    private val stores: Stores,
    private val indexes: ListIndexes,
    private val kept: KeptModels,
) {
    @EventListener
    fun graded(event: WorkGradeChangeEvent) {
        if (!event.merged) changed(event.type, event.items)
    }

    @EventListener
    fun marked(event: WorkInterestChangeEvent) {
        if (!event.merged) changed(event.type, event.items)
    }

    private fun changed(typeId: String, items: List<ItemKey>) {
        background.start("list-marks-$typeId") {
            val type = stores.type(typeId) ?: return@start
            val neutral by lazy { kept.neutral(type) }
            indexes.of(typeId).updateMarks { db ->
                val values = HashMap<ItemKey, RowValues>()
                items.groupBy({ it.source }, { it.id }).forEach { (source, ids) ->
                    val s = type.source(source) ?: return@forEach
                    val marks = s.interest.ofItems(ids)
                    val middle = if (marks.values.any { it.level == Interest.NEUTRAL }) neutral else null
                    val predictions = ListPredictions.of(db, source, ids)
                    ListRows.valuesOf(s, predictions, marks, middle, ids).forEach { (id, row) ->
                        values[ItemKey(source, id)] = row
                    }
                }
                values
            }
        }
    }
}
