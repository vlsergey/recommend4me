package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.PageRefinement
import io.github.vlsergey.recommend4me.api.model.SearchFit
import io.github.vlsergey.recommend4me.api.model.SearchJudgment
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.item.versions
import io.github.vlsergey.recommend4me.onnx.TinyModels
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.Stores
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The search of a content type as the user asks of it, and the reranker of the build as the user has it: its model in
 * the folder of the models, taken out after the scenario.
 */
class SearchSteps(
    private val search: SearchController,
    private val items: ItemsController,
    private val folder: DataFolder,
    private val plugins: Plugins,
    private val stores: Stores,
) {
    /** The files the scenario put in the folder of the models. */
    private val placed = ArrayList<Path>()

    /** The last search: of the type, by the line, the page of the list it showed. */
    private class Shown(val type: String, val line: String, val page: ItemPage)

    private var shown: Shown? = null

    @When("the user has the search of {string} learn anew")
    fun learnAnew(type: String) = assertEquals(204, search.fitSearch(type).statusCode.value())

    /**
     * The reranker of the build ready: its graph and its tokenizer in the folder of the models — a model of a few words
     * whose word on a pair is how many pieces it read ([TinyModels.pieceCountGraph]).
     */
    @Given("the reranker's model is in the folder of the models")
    fun rerankerReady() {
        val models = folder.root.resolve("models").also { Files.createDirectories(it) }
        val tokenizer = models.resolve(RERANKER_TOKENIZER).also { TinyModels.tokenizer(it, WORDS) }
        val graph = models.resolve(RERANKER_MODEL).also { TinyModels.pieceCountGraph(it) }
        placed += listOf(tokenizer, graph)
        assertNotNull(plugins.reranker(), "the reranker ready")
    }

    /**
     * The works the search of the [type] by the [line] finds, as its page shows them, a row a work found: the field its
     * snippet is "found in", whether it was found "by" its "words" or its "meaning", the words "marked" in the snippet
     * — each passage apart by "|" —, and that the "reranker" of the build "read" it against the line: among the
     * versions of the page shown as the reranker read the works found.
     */
    @Then("the search of {string} by {string} finds:")
    fun finds(type: String, line: String, rows: DataTable) {
        val versions = items.versions(type, ItemQuery(search = line))
        val page = versions.last()
        shown = Shown(type, line, page)
        // The versions of the page shown while the reranker read the works found
        val reranking = versions.dropLast(1).filter { it.refining == PageRefinement.RERANKING }
        rows.asMaps().forEach { row ->
            val work = row.getValue("work")!!
            val key = keyOf(type, work)
            val summary = page.items.firstOrNull { it.source == key.source && it.item == key.id }
            assertNotNull(summary, "$work found among ${page.items.map { it.title }}")
            val match = summary.searchMatch
            row["found in"]?.let { assertEquals(it, match?.field, "where $work is found") }
            row["by"]?.let { assertEquals(it == "meaning", match?.byMeaning, "what $work is found by") }
            row["marked"]?.let { marked ->
                val highlights = match!!.highlights.map { match.text.substring(it.start, it.end) }
                assertEquals(marked.split("|"), highlights, "the words of $work marked")
            }
            row["reranker"]?.let { read ->
                assertEquals("read", read, "a work found the reranker read")
                assertTrue(reranking.isNotEmpty(), "the reranker at work on the works of $line")
                assertTrue(
                    reranking.any { v -> v.items.any { it.source == key.source && it.item == key.id } },
                    "$work among the works the reranker read",
                )
            }
        }
    }

    /**
     * The user's word on how the snippet a work is shown with by the last search answers the line, a row a work: a
     * feature of the order of what a search finds is learnt of.
     */
    @When("the user judges the snippets the works are shown with:")
    fun judges(rows: DataTable) {
        val shown = assertNotNull(shown, "a search made")
        rows.asMaps().forEach { row ->
            val key = keyOf(shown.type, row.getValue("work")!!)
            val summary = shown.page.items.first { it.source == key.source && it.item == key.id }
            val match = assertNotNull(summary.searchMatch, "a snippet shown")
            val fit = SearchFit.valueOf(row.getValue("fit")!!.uppercase())
            val judged = SearchJudgment(shown.line, key.source, key.id, match.field, match.text, fit)
            assertEquals(204, search.judgeSearch(shown.type, judged).statusCode.value())
        }
    }

    /** The key of the work its site names so, among the sites of the [type]. */
    private fun keyOf(type: String, work: String): ItemKey {
        val source = stores.type(type)!!.sources.firstOrNull { it.items.idOf(work) != null }
        assertNotNull(source, "a work $work of $type")
        return ItemKey(source.id, source.items.idOf(work)!!)
    }

    /** The search of the [type] learnt how much every feature the works are found by weighs, as its quality tells. */
    @Then("the search of {string} weighs the features the works are found by")
    fun weighs(type: String) {
        val quality = assertNotNull(search.getSearchQuality(type).body, "the search learnt")
        assertTrue(quality.weights.isNotEmpty(), "$quality")
    }

    @After
    fun taken() {
        placed.forEach { Files.deleteIfExists(it) }
        placed.clear()
    }

    companion object {
        /**
         * The content type of the scenario of a work of more windows than the reranker reads, and its site: its windows
         * no other scenario's search reads, nor the centre of its windows learnt anew.
         */
        const val TYPE = "chaptered"
        const val SITE = "chapteredsite"

        /** The files of the reranker of the build (bge-reranker-v2-m3) in the folder of the models. */
        private const val RERANKER_MODEL = "bge-reranker-v2-m3-fp16.onnx"
        private const val RERANKER_TOKENIZER = "bge-reranker-v2-m3-tokenizer.json"

        /** The words the reranker's tokenizer knows. */
        private val WORDS = listOf("dragon", "sleeps", "the", "hill", "hero", "walks", "on", ".")
    }
}
