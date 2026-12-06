package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorMergedBy
import io.github.vlsergey.recommend4me.api.model.AuthorOfferRow
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.SiteAuthorKey
import io.github.vlsergey.recommend4me.author.AuthorOffersController
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.duplicate.PairComparisonsController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.scenario.duplicate.DuplicateSteps
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The authors of the sites, as a site names them and as the user answers on two of them; the offers of two authors who
 * may be one person, and the model of the authors' pairs as the page of the models shows it.
 */
class AuthorSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val contexts: SourceContexts,
    private val corrections: CorrectionsController,
    private val authors: AuthorsController,
    private val offerPages: AuthorOffersController,
    private val models: ModelsController,
    private val comparisons: PairComparisonsController,
    private val duplicates: DuplicateSteps,
    private val background: HeldBackground,
) {
    /** The cells of the [rows] of a table, an empty one empty. */
    private fun cells(rows: DataTable): List<List<String>> = rows.asLists().map { row -> row.map { it.orEmpty() } }

    /** The normalized author the author [key] of the [source] is bound to. */
    private fun authorOf(source: String, key: String): Long =
        stores.source(source)!!.authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")

    /** Every offer of the type's authors, answered or not, in the order of the page. */
    private fun offers(type: String): List<AuthorOfferRow> =
        offerPages.getAuthorOffers(type, AuthorSaid.ALL, null, null, null, 0, MAX_PAGE).body!!.offers

    /** The offer of the two authors of the sites; none when they are not offered. */
    private fun offerOf(type: String, a: Pair<String, String>, b: Pair<String, String>): AuthorOfferRow? {
        val two = setOf(authorOf(a.first, a.second), authorOf(b.first, b.second))
        return offers(type).firstOrNull { setOf(it.first, it.second) == two }
    }

    /**
     * Of every row, two works — of [SITE_A] and of [SITE_B] — each by an author (key, name), the user saying the two
     * are one work: "| work | title | author | name | work | author | name |".
     */
    @Given("works of the two sites said one work of {string}, by their authors:")
    fun saidOne(type: String, rows: DataTable) {
        cells(rows).forEach { row ->
            val (a, b) = row[A_WORK] to row[B_WORK]
            siteWorks.send(
                SITE_A,
                mapOf("work" to a, "title" to row[TITLE], "authors" to "${row[A_AUTHOR]}:${row[A_NAME]}"),
            )
            siteWorks.send(
                SITE_B,
                mapOf("work" to b, "title" to row[TITLE], "authors" to "${row[B_AUTHOR]}:${row[B_NAME]}"),
            )
            background.run()
            duplicates.oneWork(row[A_WORK], SITE_A, row[B_WORK], SITE_B, type)
        }
    }

    /**
     * Of every row, the author of [SITE_A] and the author of [SITE_B] said one person or different, by the [verdict].
     */
    @When("the user says the authors of the two sites are {word}:")
    fun saysOfRows(verdict: String, rows: DataTable) =
        cells(rows).forEach { (a, b) -> says(a, SITE_A, b, SITE_B, verdict) }

    /** The rows of the offers as the user last read them: a page reloaded is compared with them. */
    private var read: List<AuthorOfferRow> = emptyList()

    @When("the user reads the offers of {string}")
    fun reads(type: String) {
        read = offers(type)
        assertTrue(read.isNotEmpty(), "offers to read")
    }

    /**
     * The offers read anew: of every pair both authors still authors — the pairs of one merged into another gone from
     * the store, not left for the interface to hide —, and of those read before, [count] gone so.
     */
    @Then(
        "the offers of {string} read anew hold no pair of an author merged into another, " +
            "{int} of those read before gone"
    )
    fun readAnew(type: String, count: Int) {
        val authors = stores.type(type)!!.authors
        val anew = offers(type)
        anew.forEach { assertTrue(authors.exists(it.first) && authors.exists(it.second), "${it.first}|${it.second}") }
        val gone = read.filter { r -> anew.none { it.first == r.first && it.second == r.second } }
        assertEquals(count, gone.size, "${gone.map { "${it.first}|${it.second}" }}")
        assertTrue(
            gone.all { !authors.exists(it.first) || !authors.exists(it.second) },
            "only the pairs of an author gone",
        )
    }

    @When("the user looks for the authors' duplicates of {string}")
    fun search(type: String) {
        assertEquals(202, authors.searchAuthorDuplicates(type).statusCode.value())
        background.run()
    }

    @When("the user says the authors {string} of {string} and {string} of {string} are {word}")
    fun says(a: String, aSource: String, b: String, bSource: String, verdict: String) =
        answer(a, aSource, b, bSource, verdict, null)

    @When("the model {string} says the authors {string} of {string} and {string} of {string} are {word}")
    fun modelSays(model: String, a: String, aSource: String, b: String, bSource: String, verdict: String) =
        answer(a, aSource, b, bSource, verdict, model)

    /** The word [verdict] on the two authors of the sites, said by the user by hand, or by the model [saidBy]. */
    private fun answer(a: String, aSource: String, b: String, bSource: String, verdict: String, saidBy: String?) {
        val word =
            when (verdict) {
                "one-person" -> AuthorAnswer.Verdict.SAME
                "different" -> AuthorAnswer.Verdict.DIFFERENT
                "partly-one" -> AuthorAnswer.Verdict.PARTIAL
                else -> error("No word $verdict")
            }
        val answer = AuthorAnswer(SiteAuthorKey(aSource, a), SiteAuthorKey(bSource, b), word, saidBy)
        assertEquals(204, authors.answerAuthors(answer).statusCode.value())
        background.run()
    }

    @Then(
        "the offer of the authors {string} of {string} and {string} of {string} of {string} tells it was said by " +
            "{string}"
    )
    fun offerSaidBy(a: String, aSource: String, b: String, bSource: String, type: String, model: String) {
        val offer = assertNotNull(offerOf(type, aSource to a, bSource to b), "$a and $b offered")
        assertEquals(AuthorOfferRow.Said.DIFFERENT, offer.said)
        assertEquals(model, offer.saidBy)
    }

    @Then(
        "the offer of the authors {string} of {string} and {string} of {string} of {string} tells it was said by the " +
            "user"
    )
    fun offerSaidByUser(a: String, aSource: String, b: String, bSource: String, type: String) {
        val offer = assertNotNull(offerOf(type, aSource to a, bSource to b), "$a and $b offered")
        assertEquals(AuthorOfferRow.Said.DIFFERENT, offer.said)
        assertNull(offer.saidBy)
    }

    @Then("the authors {string} of {string} and {string} of {string} of {string} are one, merged by {string}")
    fun mergedBy(a: String, aSource: String, b: String, bSource: String, type: String, model: String) {
        val id = authorOf(aSource, a)
        assertEquals(id, authorOf(bSource, b), "$a and $b one author")
        val merged = authors.getAuthor(type, id).body!!.sites.mapNotNull { it.mergedBy }
        assertEquals(listOf(AuthorMergedBy.By.USER to model), merged.map { it.by to it.saidBy })
    }

    @Then("the authors {string} of {string} and {string} of {string} of {string} are offered with a chance")
    fun offered(a: String, aSource: String, b: String, bSource: String, type: String) {
        val offer = assertNotNull(offerOf(type, aSource to a, bSource to b), "$a and $b offered")
        val chance = assertNotNull(offer.chance, "the chance of $a and $b").toDouble()
        assertTrue(chance in 0.0..1.0, "$chance")
    }

    @Then(
        "the authors {string} of {string} and {string} of {string} of {string} are offered with how far their " +
            "manners are apart"
    )
    fun mannerShown(a: String, aSource: String, b: String, bSource: String, type: String) {
        val offer = assertNotNull(offerOf(type, aSource to a, bSource to b), "$a and $b offered")
        val manner = assertNotNull(offer.manner, "how far the manners of $a and $b are apart").toDouble()
        assertTrue(manner in 0.0..2.0, "$manner")
    }

    @Then("the offers of the authors of {string} are ordered by their chance")
    fun ordered(type: String) {
        val chances = offers(type).map { assertNotNull(it.chance).toDouble() }
        assertEquals(chances.sortedDescending(), chances)
    }

    @Then(
        "the authors {string} of {string} and {string} of {string} of {string} are likelier one person than " +
            "{string} of {string} and {string} of {string}"
    )
    fun likelier(
        a: String,
        aSource: String,
        b: String,
        bSource: String,
        type: String,
        c: String,
        cSource: String,
        d: String,
        dSource: String,
    ) {
        val more = assertNotNull(offerOf(type, aSource to a, bSource to b)?.chance).toDouble()
        val less = assertNotNull(offerOf(type, cSource to c, dSource to d)?.chance).toDouble()
        assertTrue(more > less, "$more against $less")
    }

    @Then("the model of the authors' pairs of {string} learnt of authors merged and authors told apart")
    fun learnt(type: String) {
        val m = models.listModels(type).body!!.single { it.kind == ModelState.Kind.AUTHOR_PAIRS }
        assertNotNull(m.fittedAt, "fitted")
        assertTrue((m.answers?.get("SAME") ?: 0) >= 1, "${m.answers}")
        assertTrue((m.answers?.get("DIFFERENT") ?: 0) >= 1, "${m.answers}")
        assertEquals(m.method, m.methods?.first())
        assertNotNull(m.quality, "the concordance of the pairs held out")
    }

    /** The plugins of pairs compared on the [search] of the [type] — "pairs" of works, "authorPairs" — in the queue. */
    @When("the user compares the plugins of the {word} of {string}")
    fun compares(search: String, type: String) {
        val started =
            when (search) {
                "pairs" -> comparisons.startPairComparison(type)
                "authorPairs" -> authors.startAuthorPairComparison(type)
                else -> error("No search $search")
            }
        assertEquals(200, started.statusCode.value())
        background.run()
    }

    @Then("every plugin of the {word} of {string} is measured on the pairs answered")
    fun measured(search: String, type: String) {
        val comparison =
            when (search) {
                "pairs" -> comparisons.getPairComparison(type)
                "authorPairs" -> authors.getAuthorPairComparison(type)
                else -> error("No search $search")
            }.body!!
        assertNotNull(comparison.finishedAt, "ended")
        assertTrue(comparison.answered > 0, "answered ${comparison.answered}")
        comparison.methods.forEach { assertEquals(MethodQuality.State.DONE, it.state, "${it.method}: ${it.error}") }
    }

    companion object {
        /**
         * The content type of the scenarios of the authors' pairs and its two sites, naming the works' authors
         * ([io.github.vlsergey.recommend4me.SitePlugins]): their model learns of their words alone.
         */
        const val TYPE = "penned"
        const val SITE_A = "penneda"
        const val SITE_B = "pennedb"

        /** The places of a row of the works said one work: the first work, the title, its author, the second's. */
        private const val A_WORK = 0
        private const val TITLE = 1
        private const val A_AUTHOR = 2
        private const val A_NAME = 3
        private const val B_WORK = 4
        private const val B_AUTHOR = 5
        private const val B_NAME = 6

        /** The offers a page holds at most: every one of the application of the tests. */
        private const val MAX_PAGE = 200
    }
}
