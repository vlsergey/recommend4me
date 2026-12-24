package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.PENDING_VALUES
import kotlin.test.Test
import kotlin.test.assertEquals

class ListDocumentsTest {
    @Test
    fun `an item's row is appended in the order of the columns of the script`() {
        val grade = listOf("GRADED", "RATED_AT")
        val scores = listOf("PREDICTION", "INTEREST", "MODEL_INTEREST", "EXPECTED")
        assertEquals(listOf("ITEM_KEY") + grade + scores, PENDING_VALUES.fields().map { it.name })
        val appended =
            listOf(
                "ITEM_KEY",
                "SOURCE",
                "WORK",
                "WORK_RANK",
                "LINKED",
                "UPDATED",
                "ADDED",
            ) +
                grade +
                "FIELDS_SET" +
                scores +
                "TITLE" +
                WorkDatum.entries.map { it.column.name } +
                WorkStage.entries.map { it.column.name }
        assertEquals(appended, ITEM.fields().map { it.name })
    }
}
