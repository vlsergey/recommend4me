package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorEntryRequest
import io.github.vlsergey.recommend4me.api.model.FoundAuthorEntry
import io.github.vlsergey.recommend4me.api.model.MethodChoice
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.PairModels
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/** The authors bound by the user to the entries of the catalogues, and the plugin of the chances of their pairs. */
class AuthorEntrySteps(
    private val stores: Stores,
    private val authors: AuthorsController,
    private val models: PairModels,
    private val background: HeldBackground,
) {
    private var found: List<FoundAuthorEntry> = emptyList()

    /** The plugin of the authors' pairs before the scenario chose one: what it chooses back. */
    private var before: String? = null

    /** The normalized author the author [key] of the [source] is bound to. */
    private fun authorOf(source: String, key: String): Long =
        stores.source(source)!!.authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")

    @When("the user looks for the entries named {string} for the authors of {string}")
    fun lookedFor(name: String, type: String) {
        found = authors.findAuthorEntries(type, name).body!!
    }

    @Then("the entry {string} of {string} is found with no author")
    fun noAuthor(entry: String, catalogue: String) = assertEquals(emptyList(), entryOf(entry, catalogue).authors)

    @Then("the entry {string} of {string} is found with the author {string} of {string}")
    fun withAuthor(entry: String, catalogue: String, author: String, source: String) =
        assertEquals(listOf(authorOf(source, author)), entryOf(entry, catalogue).authors.map { it.id })

    private fun entryOf(entry: String, catalogue: String) = found.single {
        it.entry == entry && it.catalogue == catalogue
    }

    @When("the user binds the author {string} of {string} to the entry {string} of {string}")
    fun bound(author: String, source: String, entry: String, catalogue: String) =
        bind(author, source, entry, catalogue, true)

    @When("the user unbinds the author {string} of {string} from the entry {string} of {string}")
    fun unbound(author: String, source: String, entry: String, catalogue: String) =
        bind(author, source, entry, catalogue, false)

    private fun bind(author: String, source: String, entry: String, catalogue: String, bound: Boolean) {
        val request = AuthorEntryRequest(catalogue, entry, bound)
        assertEquals(204, authors.bindAuthorEntry(authorOf(source, author), request).statusCode.value())
    }

    @When("the user chooses the plugin {string} for the authors' pairs of {string}")
    fun chosen(plugin: String, type: String) {
        before = models.authorScorer(type)?.id
        assertEquals(204, authors.chooseAuthorPairMethod(type, MethodChoice(plugin)).statusCode.value())
        assertEquals(plugin, models.authorScorer(type)?.id)
        background.run()
    }

    @Then("a plugin {string} for the authors' pairs of {string} is refused")
    fun refused(plugin: String, type: String) =
        assertNotFound(Refusal.NO_SCORER) { authors.chooseAuthorPairMethod(type, MethodChoice(plugin)) }

    @When("the user chooses back the plugin the authors' pairs of {string} had")
    fun chosenBack(type: String) {
        val plugin = before ?: return
        assertEquals(204, authors.chooseAuthorPairMethod(type, MethodChoice(plugin)).statusCode.value())
        background.run()
    }
}
