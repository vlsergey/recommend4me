package io.github.vlsergey.recommend4me.scenario.stage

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
    /** Where the stages stood of the works when the scenario noted them, by the works. */
    private val noted = HashMap<ItemKey, WorkStages>()

    /** The vector of a work's title when the scenario noted it, by the works. */
    private val titles = HashMap<ItemKey, ByteArray>()

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun stagesOf(key: ItemKey): WorkStages =
        WorkStages.of(lists.of(stores.typeOf(key.source).id), key.source, listOf(key.id)).getValue(key.id)

    private fun stages(names: String) = names.split(", ").map { WorkStage.valueOf(it) }

    @Then("where the stages stand of the work {string} of {string} is noted")
    fun note(work: String, source: String) {
        val key = keyOf(source, work)
        noted[key] = stagesOf(key)
    }

    @Then("the stage {word} did the work {string} of {string}")
    fun did(stage: String, work: String, source: String) =
        assertTrue(stagesOf(keyOf(source, work))[WorkStage.valueOf(stage)] > 0, "$stage of $work")

    @Then("the stages {string} of the work {string} of {string} stand as noted")
    fun asNoted(names: String, work: String, source: String) {
        val key = keyOf(source, work)
        stages(names).forEach { assertEquals(noted.getValue(key)[it], stagesOf(key)[it], "$it of $work") }
    }

    @Then("the stage {word} did the work {string} of {string} again since noted")
    fun again(stage: String, work: String, source: String) {
        val key = keyOf(source, work)
        val it = WorkStage.valueOf(stage)
        assertTrue(stagesOf(key)[it] > noted.getValue(key)[it], "$stage of $work looked at again")
    }

    /** The texts and the vector of the title the document of the work in the index of the list holds. */
    private fun held(key: ItemKey): Map<String, ByteArray> {
        val fields = listOf(TITLE.field(), ListTexts.textField(ANNOTATION))
        val index = lists.of(stores.typeOf(key.source).id)
        return HeldTexts.of(index, listOf(key), fields)[key].orEmpty()
    }

    private fun String.field() = ListTexts.vectorField(plugins.textEncoder()!!.id, this)

    @Then("the document of the work {string} of {string} holds the vector of its title and its annotation {string}")
    fun holds(work: String, source: String, annotation: String) {
        val key = keyOf(source, work)
        val held = held(key)
        assertTrue(TITLE.field() in held, "the vector of the title")
        assertEquals(annotation, String(held.getValue(ListTexts.textField(ANNOTATION))))
        titles[key] = held.getValue(TITLE.field())
    }

    @Then("the document of the work {string} of {string} holds the vector of its new title")
    fun newTitle(work: String, source: String) {
        val key = keyOf(source, work)
        assertFalse(titles.getValue(key).contentEquals(held(key).getValue(TITLE.field())), "the new title's vector")
    }

    /** The index of the list marked current as of nought, its writing planned as at a start. */
    @When("the index of the list of {string} is marked current as of nought and planned at a start")
    fun nought(type: String) {
        val index = lists.of(type)
        ListCursors.nought(index)
        index.commit()
        indexing.plan(type, "start")
        background.run()
    }

    @Then("the index of the list of {string} was written again of the site {string}")
    fun writtenAgain(type: String, source: String) = assertTrue(ListCursors(lists.of(type)).written(source) > 0)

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
    }
}
