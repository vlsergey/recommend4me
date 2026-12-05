package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetChoice
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.InterestRequest
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.ItemSort
import io.github.vlsergey.recommend4me.api.model.ItemView
import io.github.vlsergey.recommend4me.api.model.ModelState
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.SearchFit
import io.github.vlsergey.recommend4me.api.model.SearchJudgment
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.TypesController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.i18n.TranslationsController
import io.github.vlsergey.recommend4me.item.ExplanationController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.model.ModelsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired

/**
 * The whole application with a source of its own: a page captured from the browser becomes an item, a grade is kept, a
 * correction shows, the list filters and sorts.
 */
class ScenarioTest : BaseTest() {

    /** A site whose pages are "<id>|<title>|<tags>|<annotation>". */
    class TestSource : Source {
        override val id = "test"
        override val contentType = "books"
        override val homepage = "https://test.example"
        /** The columns of its texts in the item's row. */
        override val migrations = listOf("classpath:db/test-sites")

        override val pageDecor: PageDecor? = null
        override val schema =
            SourceSchema(
                facets = listOf(FacetDef("tag", filter = true, searchWeight = 0.9f, onCard = true)),
                numbers = listOf(NumberDef("likes", sortable = true, filterable = true)),
                texts = listOf(TextDef("annotation", block = "text:annotation")),
            )
        override val pageDownload: PageDownload? = null

        override val catalogueJobs: CatalogueJobs? = null
        override val capturePatterns = listOf(Regex("https://test\\.example/work/.*"))

        override fun itemUrl(siteId: String) = "https://test.example/work/$siteId"

        override fun capture(page: CapturedPage, context: SourceContext): List<Long> {
            val fields = page.html.split('|')
            val (site, title, tags) = fields
            val annotation = fields[3]
            val updated = Instant.parse("2026-01-0${site.last()}T00:00:00Z")
            val id = context.items.upsert(ItemHead(site, itemUrl(site), title, updatedAt = updated), page.capturedAt).id
            context.items.setFacet(id, "tag", tags.split(',').map { FacetValue(it, it.uppercase()) })
            context.items.setNumbers(id, mapOf("likes" to site.last().digitToInt().toDouble()))
            context.items.setTexts(id, mapOf("annotation" to annotation))
            return listOf(id)
        }
    }

    @Autowired lateinit var captures: CaptureController

    @Autowired lateinit var items: ItemsController
    @Autowired lateinit var listIndexing: ListIndexing
    @Autowired lateinit var searchController: SearchController
    @Autowired lateinit var models: ModelsController
    @Autowired lateinit var filtersController: FiltersController
    @Autowired lateinit var explanationController: ExplanationController
    @Autowired lateinit var gradesController: GradesController
    @Autowired lateinit var marksController: MarksController

    @Autowired lateinit var corrections: CorrectionsController

    @Autowired lateinit var types: TypesController

    @Autowired lateinit var translations: TranslationsController

    private fun capture(body: String) =
        captures.capturePage(CaptureRequest("https://test.example/work/${body.substringBefore('|')}", body)).body!!

    private fun list(
        view: ItemView = ItemView.ALL,
        sort: ItemSort = ItemSort.SCORE,
        sortNumber: String? = null,
        facets: List<FacetChoice>? = null,
        range: List<String>? = null,
    ): ItemPage {
        // The index of the list written of what changed, as the background does a second after
        inBackground {
            listIndexing.writeWaiting("books")
        }
        return items.page(
            "books",
            // Of its own site alone: the one application of the tests holds the other classes' works too
            ItemQuery(
                view = view,
                sort = sort,
                sortNumber = sortNumber,
                facets = facets,
                sources = listOf("test"),
                ranges = range,
            ),
        )
    }

    @Test
    fun `a captured page becomes an item that can be graded, corrected, filtered and sorted`() {
        captured()
        describedByKeys()
        graded()
        filteredAndSorted()
        searchJudged()
        linkedAsOneWork()
        removedAndSeenAgain()
    }

    /** The pages of the test site captured, a page of another site not. */
    private fun captured() {
        assertEquals("test", capture("w1|Dragons|fantasy,dragons|A boy finds a dragon egg").source)
        capture("w2|Office|romance|A romance at the office")
        capture("w3|Knights|fantasy|Knights and castles")
        assertEquals(emptyList(), captures.capturePage(CaptureRequest("https://elsewhere.example/", "x")).body!!.items)
    }

    /**
     * The content type and its source told by the keys of their words, the words of a source's namespace its plugin's.
     */
    private fun describedByKeys() {
        val type = types.listTypes().body!!.single { it.id == "books" }
        // The server words nothing: a source's own things by the keys of its namespace, the standard ones of the
        // standard
        val source = type.sources.single { it.id == "test" }
        assertEquals("test:facet.tag", source.facets.single { it.key == "tag" }.labelKey)
        assertEquals("standard:facet.universe", source.facets.single { it.key == "universe" }.labelKey)
        assertEquals("test:number.likes", source.numbers.single().labelKey)
        assertEquals("test:text.annotation", source.texts.single().labelKey)
        // The words of a source's namespace are its plugin's, laid out as they are; of no plugin or language, none
        val words = translations.translations("test", "en")
        assertEquals(200, words.statusCode.value())
        assertEquals("application/json;charset=UTF-8", words.headers.contentType.toString())
        assertTrue("\"facet.tag\": \"Tag\"" in String(words.body!!, Charsets.UTF_8))
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations("test", "ru") }
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations("nobody", "en") }
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations("test", "xx") }
        // An id of dotted words ("author.today") is a namespace; a path is not
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations("no.such.plugin", "en") }
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations("..", "en") }
    }

    /** The newest updated first; a grade kept and the list's views by it. */
    private fun graded() {
        val updated = list(sort = ItemSort.UPDATED)
        assertEquals(3, updated.total)
        assertEquals(idOf("test", "w3"), updated.items.first().item)

        assertEquals(5, gradesController.rateItem("test", idOf("test", "w1"), RatingRequest(5)).body!!.grade)
        assertEquals(1, list(view = ItemView.RATED).total)
        assertEquals(2, list(view = ItemView.UNRATED).total)
    }

    /**
     * The site's tags not corrected; the list filtered by them, sorted by a number and limited to its range; the
     * filters of the content type.
     */
    private fun filteredAndSorted() {
        val (w1, w2, w3) = listOf("w1", "w2", "w3").map { idOf("test", it) }
        // The site's tags are its word, not corrected; the list is filtered by them
        val siteField =
            assertThrows<Refused> {
                corrections.correctFacet("test", w2, FacetCorrection(facet = "tag", added = true, key = "fantasy"))
            }
        assertEquals(Refusal.SITE_FIELD, siteField.refusal)
        assertEquals(mapOf("field" to "test:facet.tag"), siteField.params)
        assertEquals(
            "standard:error.siteField",
            siteField.refusal.problem(siteField.status, siteField.message!!, siteField.params).properties!!["code"],
        )
        assertEquals(2, list(facets = listOf(FacetChoice("test.tag", hidden = listOf("romance")))).total)
        val notFantasy = list(facets = listOf(FacetChoice("test.tag", hidden = listOf("fantasy", "dragons"))))
        assertEquals(listOf(w2), notFantasy.items.map { it.item })
        // The values shown alone, when fewer: every other hidden, the hidden list not read
        val dragons =
            list(facets = listOf(FacetChoice("test.tag", hidden = listOf("dragons"), shown = listOf("dragons"))))
        assertEquals(listOf(w1), dragons.items.map { it.item })
        assertEquals(0, list(facets = listOf(FacetChoice("test.tag", shown = emptyList()))).total)

        assertEquals(w3, list(sort = ItemSort.NUMBER, sortNumber = "test.likes").items.first().item)
        // Limited to a range of a number, both ends included, an end left out open
        assertTrue("test.likes" in types.listTypes().body!!.single { it.id == "books" }.filterNumbers.map { it.id })
        assertEquals(setOf(w2, w3), list(range = listOf("test.likes=2..3")).items.map { it.item }.toSet())
        assertEquals(setOf(w1, w2), list(range = listOf("test.likes=..2")).items.map { it.item }.toSet())
        assertEquals(listOf(w3), list(range = listOf("test.likes=3..")).items.map { it.item })
        // A number no source has limits nothing; a range not understood is refused
        assertEquals(3, list(range = listOf("other.parts=1..1")).total)
        assertEquals(
            mapOf("range" to "test.likes=a..2"),
            assertThrows<Refused> { list(range = listOf("test.likes=a..2")) }.params,
        )
        assertEquals("A boy finds a dragon egg", items.getItem("test", w1).body!!.texts.single().content)
        // The source's filter facet, and the kind, the universe, the characters, the pairings, the tags, the language
        // and the age rating the application gives every book
        val filters = filtersController.listFacets("books").body!!
        // Among the filters of every site of the one application of the tests, in their order
        val expected =
            listOf(
                "test.tag",
                "kind",
                "universe",
                "characters",
                "secondary-characters",
                "pairings",
                "tags",
                "languages",
                "age-rating",
            )
        assertEquals(expected.toSet(), filters.map { it.id }.filter { it in expected }.toSet())
        // The age rating a scale: every value of it in its order, a value no work has too
        val rating = filters.single { it.id == "age-rating" }
        assertEquals(true, rating.ordered)
        assertEquals(
            listOf("g", "pg-13", "r", "nc-17", "nc-21"),
            filtersController.listFilterValues("books", rating.id, null, 0, 50, null).body!!.propertyValues.map {
                it.key
            },
        )
        valuesPaged()
    }

    /**
     * The values of the site's tags a page at a time, the most works first, then by the key; of a name holding a line,
     * any case; the values a choice names told besides wherever they stand — of the filter and of the values to add.
     */
    private fun valuesPaged() {
        // The site's tags a page at a time, the most works first, then by the key; of a name holding a line, any case;
        // the values a choice names told besides wherever they stand
        fun tags(query: String?, offset: Int, limit: Int, keys: List<String>? = null) =
            filtersController.listFilterValues("books", "test.tag", query, offset, limit, keys).body!!
        assertEquals(listOf("fantasy"), tags(null, 0, 1).propertyValues.map { it.key })
        assertEquals(3, tags(null, 0, 1).total)
        assertEquals(listOf("dragons", "romance"), tags(null, 1, 2).propertyValues.map { it.key })
        val found = tags("drag", 0, 10, listOf("romance"))
        assertEquals(listOf("dragons" to 1), found.propertyValues.map { it.key to it.items })
        assertEquals(1, found.total)
        assertEquals(listOf("romance"), found.asked!!.map { it.key })
        // The values to add, of the site's facet: the most used first; of a piece typed, of a name or a key holding it
        assertEquals("fantasy", searchController.listFacetValues("test", "tag", null, 2).body!!.first().key)
        assertEquals(
            listOf("dragons" to 1),
            searchController.listFacetValues("test", "tag", "drag", 10).body!!.map { it.key to it.items },
        )
    }

    /**
     * The user's word on a snippet a search showed — whole, in part, not at all — never on the work whole: two snippets
     * of one work judged apart; one line however typed, a word taken back when pressed again.
     */
    private fun searchJudged() {
        fun judge(query: String, item: Long, fit: SearchFit?, text: String = "A snippet of $item") =
            searchController.judgeSearch(
                "books",
                SearchJudgment(query, "test", item, field = "annotation", text = text, fit = fit),
            )
        judge("  Dragons ", idOf("test", "w1"), SearchFit.FITS)
        judge("dragons", idOf("test", "w1"), SearchFit.NOT, text = "Another snippet of w1")
        judge("dragons", idOf("test", "w2"), SearchFit.NOT)
        judge("dragons", ABSENT_WORK, SearchFit.PARTLY)
        judge("knights", idOf("test", "w3"), SearchFit.FITS)
        judge("knights", idOf("test", "w3"), null)
        // Learnt and measured in the queue, as every model is, and kept: the asking reads what was kept
        background.run()
        val quality = searchController.getSearchQuality("books").body!!
        assertEquals(listOf("dragons"), quality.queries.map { it.query })
        val line = quality.queries.single()
        assertEquals(Triple(1, 1, 2), Triple(line.relevant, line.partly, line.irrelevant))
        // On the page of the models, a model as every other: of the lines judged, not stale till a snippet is judged
        fun search() = models.listModels("books").body!!.single { it.kind == ModelState.Kind.SEARCH }
        assertEquals(1 to false, search().items to search().stale)
        judge("dragons", idOf("test", "w2"), SearchFit.PARTLY)
        assertEquals(true, search().stale)
        background.run()
        assertEquals(false, search().stale)
    }

    /** Linked, two items are one work: a grade, a mark of interest and a correction of either are of both. */
    private fun linkedAsOneWork() {
        // Linked, two items are one work: a grade of either is of both, in the list one row
        fun gradeOf(id: Long) = items.getItem("test", id).body!!.summary.grade
        corrections.linkItem("test", idOf("test", "w2"), ItemRef("test", idOf("test", "w3")))
        gradesController.rateItem("test", idOf("test", "w2"), RatingRequest(3))
        assertEquals(3, gradeOf(idOf("test", "w3")))
        assertEquals(2, list(view = ItemView.RATED).total)
        // Taken back of one, taken back of both
        gradesController.unrateItem("test", idOf("test", "w3"), null)
        assertNull(gradeOf(idOf("test", "w2")))
        assertEquals(1, list(view = ItemView.RATED).total)
        // The link taken back leaves both their grades; graded after, each is its own
        gradesController.rateItem("test", idOf("test", "w3"), RatingRequest(4))
        assertEquals(4, gradeOf(idOf("test", "w2")))
        corrections.unlinkItem("test", idOf("test", "w2"), "test", idOf("test", "w3"))
        assertEquals(4, gradeOf(idOf("test", "w2")))
        assertEquals(4, gradeOf(idOf("test", "w3")))
        gradesController.rateItem("test", idOf("test", "w2"), RatingRequest(2))
        assertEquals(4, gradeOf(idOf("test", "w3")))
        gradesController.unrateItem("test", idOf("test", "w2"), null)
        gradesController.unrateItem("test", idOf("test", "w3"), null)

        // Interesting or not, apart from the grade: one mark a work, written to each of its items, taken back of both
        fun interestOf(id: Long) = items.getItem("test", id).body!!.summary.interest
        gradesController.markInterest("test", idOf("test", "w3"), InterestRequest(true))
        corrections.linkItem("test", idOf("test", "w2"), ItemRef("test", idOf("test", "w3")))
        assertEquals(true, interestOf(idOf("test", "w2")))
        assertEquals(
            false,
            gradesController.markInterest("test", idOf("test", "w2"), InterestRequest(false)).body!!.interest,
        )
        assertEquals(false, interestOf(idOf("test", "w3")))
        gradesController.unmarkInterest("test", idOf("test", "w3"))
        assertNull(interestOf(idOf("test", "w2")))
        // A correction is of the work: seen through either item, kept by both when the work is parted
        fun correctedOf(id: Long) = stores.source("test")!!.corrections.facetsOf(id).map { it.key }
        corrections.correctFacet(
            "test",
            idOf("test", "w2"),
            FacetCorrection(facet = "tags", added = true, key = "magic"),
        )
        assertEquals(listOf("magic"), correctedOf(idOf("test", "w3")))
        corrections.unlinkItem("test", idOf("test", "w2"), "test", idOf("test", "w3"))
        assertEquals(listOf("magic"), correctedOf(idOf("test", "w2")))
        assertEquals(listOf("magic"), correctedOf(idOf("test", "w3")))
        corrections.uncorrectFacet("test", idOf("test", "w2"), "tags", "magic")
        corrections.uncorrectFacet("test", idOf("test", "w3"), "tags", "magic")
    }

    /** Removed from the library — gone from the site — with its grade and the user's answers; seen again, made anew. */
    private fun removedAndSeenAgain() {
        // The work by its number: removed, it has none; seen again, a number of its own anew
        val w1 = idOf("test", "w1")
        // Removed from the library — gone from the site — with its grade and the user's answers
        gradesController.markInterest("test", w1, InterestRequest(true))
        corrections.correctFacet("test", w1, FacetCorrection(facet = "tags", added = true, key = "magic"))
        assertEquals(204, items.removeItem("test", w1).statusCode.value())
        assertNotFound(Refusal.NO_SUCH_ITEM) { items.getItem("test", w1) }
        assertEquals(0, list(view = ItemView.RATED).total)
        assertEquals(setOf(idOf("test", "w2"), idOf("test", "w3")), list().items.map { it.item }.toSet())
        assertNotFound(Refusal.NO_SUCH_ITEM) { items.removeItem("test", w1) }
        // Seen on the site again — removed by mistake — it is made anew, as a work never seen
        capture("w1|Dragons|fantasy,dragons|A boy finds a dragon egg")
        val again = items.getItem("test", idOf("test", "w1")).body!!
        assertNull(again.summary.grade)
        assertNull(again.summary.interest)
        assertTrue(
            again.allFacets.none { f -> f.propertyValues.any { it.corrected != null } },
            "answers ${again.allFacets}",
        )
        assertEquals(3, list().total)
        // The newest in the application first: the work seen anew, however long ago it was updated on the site
        assertEquals(idOf("test", "w1"), list(sort = ItemSort.ADDED).items.first().item)
        assertEquals(idOf("test", "w3"), list(sort = ItemSort.UPDATED).items.first().item)
    }
}
