package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The marks of a site's item's review and picture as its card shows them: marked +1 or -1, taken back; a mark of
 * another number refused, of no such review or picture refused as not found.
 */
class ItemMarkSteps(
    private val stores: Stores,
    private val items: ItemsController,
    private val marks: MarksController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    @When("the user marks the picture {int} of the work {string} of {string} as one to pass the work by")
    fun passedBy(position: Int, work: String, source: String) =
        assertEquals(204, marks.markPicture(source, idOf(source, work), position, Mark(-1)).statusCode.value())

    /** The marks the card shows, a row of its "review" or its "picture" (of one each) and its mark, "none" of none. */
    @Then("the marks on the work {string} of {string} are:")
    fun shown(work: String, source: String, rows: DataTable) {
        val card = items.getItem(source, idOf(source, work)).body!!
        val shown = mapOf("review" to card.reviews.single().mark, "picture" to card.pictures.single().mark)
        rows.asLists().forEach { (what, mark) ->
            assertEquals(mark, shown.getValue(what!!)?.toString() ?: "none", what)
        }
    }

    /**
     * Marks refused, a row a mark: "review <id>" or "picture <position>", the "mark", and what it is "refused as": "no
     * such review", "no such picture", or "a mark of +1 or -1 alone".
     */
    @Then("marking on the work {string} of {string} is refused:")
    fun refused(work: String, source: String, rows: DataTable) {
        val id = idOf(source, work)
        rows.asMaps().forEach { row ->
            val (what, of) = row.getValue("what")!!.split(' ')
            val mark = Mark(row.getValue("mark")!!.toInt())
            val marking = {
                if (what == "review") marks.markReview(source, id, of, mark)
                else marks.markPicture(source, id, of.toInt(), mark)
            }
            when (row["refused as"]) {
                "no such review" -> assertNotFound(Refusal.NO_SUCH_REVIEW) { marking() }
                "no such picture" -> assertNotFound(Refusal.NO_SUCH_PICTURE) { marking() }
                else -> assertFailsWith<Refused>("$row") { marking() }
            }
        }
    }
}
