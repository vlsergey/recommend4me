package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorOfferRow
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.MethodQuality
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.SiteAuthorKey
import io.github.vlsergey.recommend4me.author.AuthorOffersController
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.author.MergedBy
import io.github.vlsergey.recommend4me.author.SiteAuthorRef
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.duplicate.PairComparisonsController
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.scenario.duplicate.DuplicateSteps
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The authors of the sites, as a site names them and as the user answers on two of them; the offers of two authors who
 * may be one person, and the model of the authors' pairs as the page of the models shows it.
 */
class AuthorSteps(
    private val stores: Stores,
    private val captures: CaptureController,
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

    /** A work the site's page gives, by the author [key] it names [name]; the author bound in the background. */
    @Given("the site {string} has the work {string} titled {string} by the author {string} named {string}")
    fun work(source: String, work: String, title: String, key: String, name: String) {
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", "$work|$title||A tale of $title||"))
        val store = stores.source(source)!!
        val id = store.items.idOf(work) ?: error("$source has no work $work")
        store.items.setFacet(id, Books.AUTHOR.key, listOf(FacetValue(key, name)))
        background.run()
    }

    /**
     * Of every row, two works — of [SITE_A] and of [SITE_B] — each by an author (key, name), the user saying the two
     * are one work: "| work | title | author | name | work | author | name |".
     */
    @Given("works of the two sites said one work of {string}, by their authors:")
    fun saidOne(type: String, rows: DataTable) {
        cells(rows).forEach { row ->
            work(SITE_A, row[A_WORK], row[TITLE], row[A_AUTHOR], row[A_NAME])
            work(SITE_B, row[B_WORK], row[TITLE], row[B_AUTHOR], row[B_NAME])
            duplicates.oneWork(row[A_WORK], SITE_A, row[B_WORK], SITE_B, type)
        }
    }

    /**
     * Of every row, two works said one work, their authors merged by the user — "| work | title | author | name | work
     * | author | name |", as [saidOne] —: what the model of the authors' pairs learns one person of.
     */
    @Given("authors of the two sites the user merged, of works said one work of {string}:")
    fun mergedOfRows(type: String, rows: DataTable) {
        saidOne(type, rows)
        cells(rows).forEach { row -> says(row[A_AUTHOR], SITE_A, row[B_AUTHOR], SITE_B, "one-person") }
    }

    /**
     * Of every row, the author of [SITE_A] and the author of [SITE_B] said one person or different, by the [verdict].
     */
    @When("the user says the authors of the two sites are {word}:")
    fun saysOfRows(verdict: String, rows: DataTable) =
        cells(rows).forEach { (a, b) -> says(a, SITE_A, b, SITE_B, verdict) }

    /**
     * The page of the author [key] of the [source] lists their account [account] of the site [site], no page of which
     * named it: an account of no name, one person with them.
     */
    @Given("the author {string} of {string} lists the account {string} of {string}, of no name")
    fun listsUnnamed(key: String, source: String, account: String, site: String) {
        val authors = stores.source(site)!!.authors
        authors.bindNew(site, listOf(account), Instant.now())
        authors.merge(
            authorOf(site, account),
            authorOf(source, key),
            Instant.now(),
            MergedBy.Place(SiteAuthorRef(source, key)),
        )
    }

    @Then(
        "the works {string} and {string} of {string} are by the account {string} named {string}, " +
            "one person with {string} of {string}"
    )
    fun byNamedAccount(
        a: String,
        b: String,
        site: String,
        account: String,
        name: String,
        other: String,
        source: String,
    ) {
        val store = stores.source(site)!!
        val works = listOf(a, b).map { store.items.idOf(it) ?: error("$site has no work $it") }
        val authorsOf = store.items.facetsOf(works).mapValues { it.value[Books.AUTHOR.key].orEmpty() }
        works.forEach { assertEquals(listOf(account), authorsOf[it], "the author of $it") }
        assertEquals(name, store.items.facetNames(Books.AUTHOR.key, listOf(account))[account])
        assertEquals(authorOf(source, other), authorOf(site, account))
    }

    @When("the user looks for the authors' duplicates of {string}")
    fun search(type: String) {
        assertEquals(202, authors.searchAuthorDuplicates(type).statusCode.value())
        background.run()
    }

    @When("the user says the authors {string} of {string} and {string} of {string} are {word}")
    fun says(a: String, aSource: String, b: String, bSource: String, verdict: String) {
        val word =
            when (verdict) {
                "one-person" -> AuthorAnswer.Verdict.SAME
                "different" -> AuthorAnswer.Verdict.DIFFERENT
                else -> error("No word $verdict")
            }
        val answer = AuthorAnswer(SiteAuthorKey(aSource, a), SiteAuthorKey(bSource, b), word)
        assertEquals(204, authors.answerAuthors(answer).statusCode.value())
        background.run()
    }

    @Then("the authors {string} of {string} and {string} of {string} of {string} are offered with a chance")
    fun offered(a: String, aSource: String, b: String, bSource: String, type: String) {
        val offer = assertNotNull(offerOf(type, aSource to a, bSource to b), "$a and $b offered")
        val chance = assertNotNull(offer.chance, "the chance of $a and $b").toDouble()
        assertTrue(chance in 0.0..1.0, "$chance")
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
