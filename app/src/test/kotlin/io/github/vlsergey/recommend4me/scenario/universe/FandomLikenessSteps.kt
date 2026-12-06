package io.github.vlsergey.recommend4me.scenario.universe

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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus

/**
 * When the likeness of the fandoms' names is learnt again: at once of the user's word on the universes; of what changed
 * by no word of the user's — the names of the sites' fandoms encoded, what a site tells of its fandoms — counted beside
 * the likeness, and learnt again once they come to a hundredth of the universes it was learnt of, the count let go
 * then; told as the application tells it, by its events. On the page of the models: learnt when the user asks, the ways
 * a site's fandom is read compared, an unknown way refused.
 */
class FandomLikenessSteps(
    private val stores: Stores,
    private val tasks: Tasks,
    private val events: ApplicationEventPublisher,
    private val models: ModelsController,
    private val page: FandomLikenessController,
    private val background: HeldBackground,
) {
    private val keeper
        get() = stores.withUniverses().first()

    private val likeness
        get() = keeper.fandomLikeness

    private fun planned() = tasks.planned.any { it.work == LEARNING }

    @Given("the likeness of the fandoms' names kept as learnt of {int} universes")
    fun learntOf(universes: Int) {
        background.run()
        likeness.keep(
            FandomLikeness(floatArrayOf(1f, 1f)),
            FandomLikenessFit(TRIED, universes, null, null),
            Instant.now(),
        )
    }

    @When("the names of {int} sites' fandoms are encoded anew")
    fun encoded(count: Int) = events.publishEvent(FandomVectorChangeEvent(count))

    @When("a site tells of its fandoms between them")
    fun siteTold() = events.publishEvent(FandomRelationChangeEvent(bySite = true))

    @When("the user says a word on the universes")
    fun userSaid() = events.publishEvent(FandomRelationChangeEvent(bySite = false))

    @Then("the likeness of the fandoms' names is not to be learnt, {int} changes counted")
    fun waits(changes: Int) {
        assertFalse(planned())
        assertEquals(changes, likeness.autoChanges())
    }

    @Then("the likeness of the fandoms' names is to be learnt") fun due() = assertTrue(planned())

    @Then("the likeness of the fandoms' names counts no change") fun letGo() = assertEquals(0, likeness.autoChanges())

    @Then("the page of the models shows the way {string} a site's fandom is read")
    fun shown(way: String) =
        assertEquals(
            way,
            models.listModels(keeper.type.id).body!!.single { it.kind == ModelState.Kind.FANDOMS }.method,
        )

    @When("the user has the likeness of the fandoms' names learnt")
    fun learnt() {
        assertEquals(HttpStatus.NO_CONTENT, page.fitFandomLikeness(keeper.type.id).statusCode)
        assertTrue(tasks.due(LEARNING), "learnt when asked")
        background.run()
    }

    @Then("the comparison of the ways a site's fandom is read ended, every way measured")
    fun compared() {
        val compared = page.getFandomWayComparison(keeper.type.id).body!!
        assertNotNull(compared.finishedAt)
        assertNull(compared.error)
        assertEquals(FandomWay.entries.map { it.name }, compared.ways.map { it.way.name })
    }

    @Then("choosing the way {string} a site's fandom is read is refused")
    fun refused(way: String) {
        val refused = assertFailsWith<Refused> { page.chooseFandomWay(keeper.type.id, MethodChoice(way)) }
        assertEquals(HttpStatus.BAD_REQUEST to Refusal.NO_SCORER, refused.status to refused.refusal)
    }

    private companion object {
        val LEARNING = Task(FandomLikenessLearning.LEARNING)

        /** The settings the likeness kept tried. */
        const val TRIED = 10
    }
}
