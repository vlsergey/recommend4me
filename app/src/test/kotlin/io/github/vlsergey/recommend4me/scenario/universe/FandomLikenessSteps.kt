package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.QueuedTask
import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.TasksController
import io.github.vlsergey.recommend4me.universe.FandomLikenessController
import io.github.vlsergey.recommend4me.universe.FandomWay
import io.github.vlsergey.recommend4me.universe.withUniverses
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus

/**
 * THE LIKENESS OF THE FANDOMS' NAMES ON THE PAGE OF THE MODELS of the type keeping the universes: learnt again at once
 * of the user's word on the universes; of what changed by no word of the user's — a site telling of its fandoms that
 * one is under another — counted beside the likeness and learnt again once they come to a hundredth of the universes it
 * was learnt of, the count let go then — as many as the page says are due. Learnt when the user asks, the ways a site's
 * fandom is read compared, one chosen — the one chosen before chosen back after the scenario —, an unknown way refused.
 */
class FandomLikenessSteps(
    private val stores: Stores,
    private val models: ModelsController,
    private val page: FandomLikenessController,
    private val tasks: TasksController,
    private val captures: CaptureController,
    private val siteWorks: SiteWorkSteps,
    private val background: HeldBackground,
) {
    /** The way a site's fandom was read before the scenario chose one: what it chooses back. */
    private var before: String? = null

    /** The changes of no word of the user's the scenario made since the likeness was learnt. */
    private var made = 0

    private val keeper
        get() = stores.withUniverses().first()

    private fun shown(): ModelState =
        models.listModels(keeper.type.id).body!!.single { it.kind == ModelState.Kind.FANDOMS }

    /**
     * The site [source] tells of two new fandoms of its works that one is under the other, as its page of the fandom
     * says: one change of no word of the user's.
     */
    private fun tellOneUnder(source: String) {
        val n = PAIRS.incrementAndGet()
        val (lower, upper) = "lk-lower-$n" to "lk-upper-$n"
        val fandoms = "$lower:Lower Reaches $n,$upper:Upper Reaches $n"
        siteWorks.send(source, mapOf("work" to "lk-w$n", "fandoms" to fandoms))
        val page = CaptureRequest("https://$source.example/words/fandom/$lower", "|$upper|")
        assertEquals(source, captures.capturePage(page).body!!.source, "the page of $lower read")
        made++
    }

    /** As many changes of no word of the user's as learn the likeness again by themselves, but one. */
    @When("the site {string} tells of its fandoms one under another, once short of the likeness learnt again")
    fun toldShort(source: String) = repeat(shown().autoChangesDue!! - 1) { tellOneUnder(source) }

    @When("the site {string} tells of its fandoms one under another once more")
    fun toldOnce(source: String) = tellOneUnder(source)

    /**
     * What the page of the models shows of the likeness of the fandoms' names, a row a fact: whether "learnt" (of the
     * universes of two names and more), whether "to be learnt" (the background work of it to come), the "changes
     * counted" since ("as many as told" of those the scenario made), the "way" a site's fandom is read, the "ways
     * compared" ("every way" of a comparison ended, every way measured).
     */
    @Then("the page of the models shows the likeness of the fandoms' names:")
    fun shows(rows: DataTable) =
        rows.asLists().drop(1).forEach { (fact, value) ->
            assertEquals(if (value == AS_TOLD) "$made" else value, told(fact!!), fact)
        }

    private fun told(fact: String): String =
        when (fact) {
            "learnt" -> shown().let { yes(it.fittedAt != null && (it.items ?: 0) > 0) }
            "to be learnt" -> yes(toCome())
            "changes counted" -> "${shown().autoChanges}"
            "way" -> shown().method.orEmpty()
            "ways compared" -> comparison()
            "every way found the universes the user made" ->
                yes(ways().all { it.first != null && it.reciprocal != null })
            else -> error("no fact \"$fact\" of the likeness of the fandoms' names")
        }

    /** Whether the learning of the likeness is to come, as the page of the background works tells it. */
    private fun toCome(): Boolean {
        val work = tasks.getTask(TaskKind.FIT_FANDOM_LIKENESS, null, null, null, null).body
        return work != null && work.state != QueuedTask.State.FINISHED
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

    /** Learnt when asked, after what the background had to do before: the changes counted till then let go. */
    @When("the user has the likeness of the fandoms' names learnt")
    fun learnt() {
        background.run()
        assertEquals(HttpStatus.NO_CONTENT, page.fitFandomLikeness(keeper.type.id).statusCode)
        assertTrue(toCome(), "learnt when asked")
        background.run()
        made = 0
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
        /** The pairs of fandoms told one under another, of every scenario of the process: each of new keys. */
        val PAIRS = AtomicInteger()

        /** The changes counted, as many as the scenario made. */
        const val AS_TOLD = "as many as told"

        fun yes(it: Boolean) = if (it) "yes" else "no"
    }
}
