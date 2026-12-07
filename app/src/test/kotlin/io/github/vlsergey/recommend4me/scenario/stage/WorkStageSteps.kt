package io.github.vlsergey.recommend4me.scenario.stage

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.HeldTexts
import io.github.vlsergey.recommend4me.worklist.ListCursors
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import io.github.vlsergey.recommend4me.worklist.ListTexts
import io.github.vlsergey.recommend4me.worklist.WorkStage
import io.github.vlsergey.recommend4me.worklist.WorkStages
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The stages of the tasks over the works, as the index of the list keeps where each stands of every work: a stage does
 * again the works whose data it reads changed, and only them; a work's document holds its texts and the vector of its
 * title; an index marked current as of nought compared whole, every stage kept; a stage of no mark yet doing, after a
 * start, every work it never did.
 */
class WorkStageSteps(
    private val stores: Stores,
    private val lists: ListIndexes,
    private val indexing: ListIndexing,
    private val plugins: Plugins,
    private val textVectors: TextVectors,
    private val background: HeldBackground,
) {
    /** Where the stages stood of the works when the scenario last looked, by the works. */
    private val looked = HashMap<ItemKey, WorkStages>()

    /** The vector of a work's title when the scenario last looked, by the works. */
    private val titles = HashMap<ItemKey, ByteArray>()

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun stagesOf(key: ItemKey): WorkStages =
        WorkStages.of(lists.of(stores.typeOf(key.source).id), key.source, listOf(key.id)).getValue(key.id)

    /**
     * Where the stages of the tasks over the works stand of the works of the site as the index of the list keeps it, a
     * row a work and a column a stage: "done" of a stage that did it, "as before" of one that stands where it stood the
     * last time the scenario looked, "again" of one that did it again since, "any" of one only looked at.
     */
    @Then("the stages of the works of {string} stand:")
    fun stand(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val key = keyOf(source, row.getValue("work")!!)
            val now = stagesOf(key)
            row.filterKeys { it != "work" }
                .forEach { (name, stands) ->
                    val stage = WorkStage.valueOf(name!!.uppercase())
                    val at = now[stage]
                    val before = looked[key]?.get(stage)
                    val told = "$name of ${row["work"]}: $at, $before before"
                    when (stands) {
                        "done" -> assertTrue(at > 0, told)
                        "as before" -> assertEquals(before, at, told)
                        "again" -> assertTrue(before != null && at > before, told)
                        else -> assertEquals("any", stands, told)
                    }
                }
            looked[key] = now
        }

    /** The texts and the vector of the title the document of the work in the index of the list holds. */
    private fun held(key: ItemKey): Map<String, ByteArray> {
        val fields = listOf(TITLE.field(), ListTexts.textField(ANNOTATION))
        val index = lists.of(stores.typeOf(key.source).id)
        return HeldTexts.of(index, listOf(key), fields)[key].orEmpty()
    }

    private fun String.field() = ListTexts.vectorField(plugins.textEncoder()!!.id, this)

    /**
     * What the document of the work in the index of the list holds, a row a text: its "title" "a vector", or "a vector
     * made anew" since the scenario last looked; its "annotation" as it is.
     */
    @Then("the list's document of the work {string} of {string} holds:")
    fun holds(work: String, source: String, rows: DataTable) {
        val key = keyOf(source, work)
        val held = held(key)
        rows.asLists().forEach { (text, holds) ->
            if (text != TITLE) assertEquals(holds, held[ListTexts.textField(text!!)]?.let { String(it) }, text)
            else {
                val vector = assertNotNull(held[TITLE.field()], "the vector of the title")
                if (holds == MADE_ANEW)
                    assertFalse(titles.getValue(key).contentEquals(vector), "the new title's vector")
                else assertEquals(A_VECTOR, holds)
                titles[key] = vector
            }
        }
    }

    /** The index of the list marked current as of nought, its writing planned as at a start, written again. */
    @Then(
        "the index of the list of {string}, marked current as of nought and planned at a start, is written again of " +
            "the site {string}"
    )
    fun nought(type: String, source: String) {
        val index = lists.of(type)
        ListCursors.nought(index)
        index.commit()
        indexing.plan(type, "start")
        background.run()
        assertTrue(ListCursors(lists.of(type)).written(source) > 0)
    }

    /**
     * The stage never did the work and keeps no mark of its source — as every stage before they kept marks, and a stage
     * or a source new.
     */
    @Given("the stage {word} never did the work {string} of {string}, keeping no mark of its site")
    fun neverDid(stage: String, work: String, source: String) {
        val it = WorkStage.valueOf(stage)
        val key = keyOf(source, work)
        val index = lists.of(stores.typeOf(source).id)
        index.set(it.column, mapOf(key to 0L))
        index.stages.forget { mark -> mark.startsWith("mark:${it.name}:") && mark.endsWith(":$source") }
        index.commit()
    }

    @When("the texts' vectors of {string} are encoded")
    fun encoded(type: String) = inBackground { textVectors.encodeNow(type) }

    private companion object {
        /** The text of a work's title, of its vectors. */
        const val TITLE = TextVectors.TITLE

        /** The text of a work's annotation. */
        const val ANNOTATION = "annotation"

        /** What the document holds of the title: a vector, or one made anew. */
        const val A_VECTOR = "a vector"
        const val MADE_ANEW = "a vector made anew"
    }
}
