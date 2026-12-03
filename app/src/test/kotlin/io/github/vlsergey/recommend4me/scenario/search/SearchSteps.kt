package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.item.page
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
        items.page(type, ItemQuery(search = line))
    }

    /** What the reranker said of the works found for the [line] is kept: a search of it again reads them. */
    @Then("the reranker's word on the works of {string} found for {string} is kept")
    fun rerankerKept(type: String, line: String) {
        val reranker = assertNotNull(plugins.reranker())
        assertTrue(stores.type(type)!!.searchScores.of(reranker.id, line).isNotEmpty(), "the reranker's scores kept")
    }

    @After
    fun taken() {
        placed.forEach { Files.deleteIfExists(it) }
        placed.clear()
    }

    private companion object {
        /** The files of the reranker of the build (bge-reranker-v2-m3) in the folder of the models. */
        const val RERANKER_MODEL = "bge-reranker-v2-m3-fp16.onnx"
        const val RERANKER_TOKENIZER = "bge-reranker-v2-m3-tokenizer.json"

        /** The words the reranker's tokenizer knows. */
        val WORDS = listOf("dragon", "sleeps", "the", "hill", "hero", "walks", "on", ".")
    }
}
