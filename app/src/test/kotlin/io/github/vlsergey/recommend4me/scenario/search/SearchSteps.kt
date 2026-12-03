package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.SearchFit
import io.github.vlsergey.recommend4me.api.model.SearchJudgment
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.item.page
import io.github.vlsergey.recommend4me.onnx.TinyModels
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.search.StoredScore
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

    /** The page of the list the last search showed. */
    private var shown: ItemPage? = null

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

    @When("the user searches the works of {string} for {string}")
    fun searches(type: String, line: String) {
        shown = items.page(type, ItemQuery(search = line))
    }

    /** What the reranker said of the works found for the [line] is kept: a search of it again reads them. */
    @Then("the reranker's word on the works of {string} found for {string} is kept")
    fun rerankerKept(type: String, line: String) {
        val reranker = assertNotNull(plugins.reranker())
        assertTrue(stores.type(type)!!.searchScores.of(reranker.id, line).isNotEmpty(), "the reranker's scores kept")
    }

    /** What the reranker said of the work found for the [line] is kept: it was read against the line. */
    @Then("the reranker's word on the work {string} of {string} found for {string} is kept")
    fun rerankerKeptOf(work: String, source: String, line: String) {
        val reranker = assertNotNull(plugins.reranker())
        val kept = stores.typeOf(source).searchScores.of(reranker.id, line)
        assertTrue(ItemKey(source, idOf(source, work)) in kept, "$work among ${kept.keys}")
    }

    /**
     * The work as the last search showed it, found by the words of the line: its [field], the words marked — each
     * passage marked apart by "|".
     */
    @Then("the work {string} of {string} is shown found by the words {string} of its {string}")
    fun shownByWords(work: String, source: String, words: String, field: String) {
        val match = assertNotNull(summaryOf(work, source).searchMatch, "a match shown")
        assertEquals(
            listOf<Any?>(field, false, words.split("|")),
            listOf(match.field, match.byMeaning, match.highlights.map { match.text.substring(it.start, it.end) }),
        )
    }

    /** The work as the last search showed it. */
    private fun summaryOf(work: String, source: String): ItemSummary {
        val id = idOf(source, work)
        val page = assertNotNull(shown, "a search made")
        return assertNotNull(page.items.firstOrNull { it.source == source && it.item == id }, "$work found")
    }

    /**
     * The user's word on how the snippet the work is shown with for the last line searched answers it: a feature of the
     * order of what a search finds is learnt of.
     */
    @When("the user judges the work {string} of {string} as shown for {string} of {string}: {word}")
    fun judges(work: String, source: String, line: String, type: String, fit: String) {
        val match = assertNotNull(summaryOf(work, source).searchMatch, "a snippet shown")
        val judged = SearchJudgment(line, source, idOf(source, work), match.field, match.text, SearchFit.valueOf(fit))
        assertEquals(204, search.judgeSearch(type, judged).statusCode.value())
    }

    /** The search of the [type] learnt how much every feature the works are found by weighs, as its quality tells. */
    @Then("the search of {string} weighs the features the works are found by")
    fun weighs(type: String) {
        val quality = assertNotNull(search.getSearchQuality(type).body, "the search learnt")
        assertTrue(quality.weights.isNotEmpty(), "$quality")
    }

    /** What a reranker of another model, of an older version, said of the work found for the [line]. */
    @Given("a reranker of another model said its word on the work {string} of {string} found for {string}")
    fun otherReranker(work: String, source: String, line: String) {
        val scores = stores.typeOf(source).searchScores
        scores.save(OTHER_RERANKER, line, mapOf(ItemKey(source, idOf(source, work)) to StoredScore(0, 0f)))
        assertTrue(scores.of(OTHER_RERANKER, line).isNotEmpty())
    }

    @Then("the word of the reranker of another model on the works of {string} found for {string} is kept no more")
    fun otherRerankerGone(type: String, line: String) =
        assertTrue(stores.type(type)!!.searchScores.of(OTHER_RERANKER, line).isEmpty())

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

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

        /** A reranker of another model than the build's. */
        private const val OTHER_RERANKER = "an-older-reranker"

        /** The files of the reranker of the build (bge-reranker-v2-m3) in the folder of the models. */
        private const val RERANKER_MODEL = "bge-reranker-v2-m3-fp16.onnx"
        private const val RERANKER_TOKENIZER = "bge-reranker-v2-m3-tokenizer.json"

        /** The words the reranker's tokenizer knows. */
        private val WORDS = listOf("dragon", "sleeps", "the", "hill", "hero", "walks", "on", ".")
    }
}
