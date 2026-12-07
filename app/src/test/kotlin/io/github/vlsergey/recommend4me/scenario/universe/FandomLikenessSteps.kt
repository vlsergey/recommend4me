package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.universe.FandomLikeness
import io.github.vlsergey.recommend4me.universe.FandomLikenessController
import io.github.vlsergey.recommend4me.universe.FandomLikenessFit
import io.github.vlsergey.recommend4me.universe.FandomLikenessLearning
import io.github.vlsergey.recommend4me.universe.FandomRelationChangeEvent
import io.github.vlsergey.recommend4me.universe.FandomVectorChangeEvent
import io.github.vlsergey.recommend4me.universe.FandomWay
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus

/**
 * THE LIKENESS OF THE FANDOMS' NAMES ON THE PAGE OF THE MODELS of the type keeping the universes: learnt again at once
 * of the user's word on the universes; of what changed by no word of the user's — the names of the sites' fandoms
 * encoded, what a site tells of its fandoms — counted beside the likeness and learnt again once they come to a
 * hundredth of the universes it was learnt of, the count let go then — the changes told as the application tells them,
 * by its events. Learnt when the user asks, the ways a site's fandom is read compared, one chosen — the one chosen
 * before chosen back after the scenario —, an unknown way refused.
 */
class FandomLikenessSteps(
    private val stores: Stores,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
    private val models: ModelsController,
    private val page: FandomLikenessController,
    private val background: HeldBackground,
) {
    /** The way a site's fandom was read before the scenario chose one: what it chooses back. */
    private var before: String? = null

    private val keeper
        get() = stores.withUniverses().first()

    private fun shown(): ModelState =
        models.listModels(keeper.type.id).body!!.single { it.kind == ModelState.Kind.FANDOMS }

    @Given("the likeness of the fandoms' names kept as learnt of {int} universes")
    fun learntOf(universes: Int) {
        background.run()
        keeper.fandomLikeness.keep(
            FandomLikeness(floatArrayOf(1f, 1f)),
            FandomLikenessFit(TRIED, universes, null, null),
            Instant.now(),
        )
    }

    /**
     * What changed of the universes, a row a change and how many "times": "the names of fandoms encoded" (so many
     * names), "a site tells of its fandoms", "the user's word".
     */
    @When("the universes change:")
    fun change(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val times = row.getValue("times")!!.toInt()
            when (val change = row.getValue("change")) {
                "the names of fandoms encoded" -> events.publishEvent(FandomVectorChangeEvent(times))
                "a site tells of its fandoms" ->
                    repeat(times) { events.publishEvent(FandomRelationChangeEvent(bySite = true)) }
                "the user's word" -> repeat(times) { events.publishEvent(FandomRelationChangeEvent(bySite = false)) }
                else -> error("no change \"$change\"")
            }
        }

    /**
     * What the page of the models shows of the likeness of the fandoms' names, a row a fact: whether "learnt" (of the
     * universes of two names and more), whether "to be learnt", the "changes counted" since, the "way" a site's fandom
     * is read, the "ways compared" ("every way" of a comparison ended, every way measured).
     */
    @Then("the page of the models shows the likeness of the fandoms' names:")
    fun shows(rows: DataTable) =
        rows.asLists().drop(1).forEach { (fact, value) -> assertEquals(value, told(fact!!), fact) }

    private fun told(fact: String): String =
        when (fact) {
            "learnt" -> shown().let { yes(it.fittedAt != null && (it.items ?: 0) > 0) }
            "to be learnt" -> yes(tasks.planned.any { it.work == LEARNING })
            "changes counted" -> "${keeper.fandomLikeness.autoChanges()}"
            "way" -> shown().method.orEmpty()
            "ways compared" -> comparison()
            "every way found the universes the user made" ->
                yes(ways().all { it.first != null && it.reciprocal != null })
            else -> error("no fact \"$fact\" of the likeness of the fandoms' names")
        }

    private fun ways() = page.getFandomWayComparison(keeper.type.id).body!!.ways

    private fun comparison(): String {
        val compared = page.getFandomWayComparison(keeper.type.id).body!!
        val every =
            compared.finishedAt != null &&
                compared.error == null &&
                compared.ways.map { it.way.name } == FandomWay.entries.map { it.name }
        return if (every) "every way" else "$compared"
    }

    @When("the user has the likeness of the fandoms' names learnt")
    fun learnt() {
        assertEquals(HttpStatus.NO_CONTENT, page.fitFandomLikeness(keeper.type.id).statusCode)
        assertTrue(tasks.due(LEARNING), "learnt when asked")
        background.run()
    }

    @When("the user compares the ways a site's fandom is read")
    fun compared() {
        assertNull(page.startFandomWayComparison(keeper.type.id).body!!.finishedAt, "compared in the queue")
        background.run()
    }

    @When("the user chooses the way {string} a site's fandom is read")
    fun chosen(way: String) {
        before = before ?: shown().method
        assertEquals(204, page.chooseFandomWay(keeper.type.id, MethodChoice(way)).statusCode.value())
        assertEquals(way, shown().method)
    }

    @Then("choosing the way {string} a site's fandom is read is refused")
    fun refused(way: String) {
        val refused = assertFailsWith<Refused> { page.chooseFandomWay(keeper.type.id, MethodChoice(way)) }
        assertEquals(HttpStatus.BAD_REQUEST to Refusal.NO_SCORER, refused.status to refused.refusal)
    }

    @After
    fun chosenBack() {
        val way = before ?: return
        page.chooseFandomWay(keeper.type.id, MethodChoice(way))
        before = null
    }

    private companion object {
        val LEARNING = Task(FandomLikenessLearning.LEARNING)

        /** The settings the likeness kept tried. */
        const val TRIED = 10

        fun yes(it: Boolean) = if (it) "yes" else "no"
    }
}
