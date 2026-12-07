package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorMergedBy
import io.github.vlsergey.recommend4me.api.model.AuthorSide
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.scenario.site.SitePage
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * An author as their card shows them — the accounts of the sites that are this person, each of its works and of why it
 * is with the others —, the places an author's page lists, an account taken out by the user, and the authors a site's
 * page names of a work.
 */
class AuthorCardSteps(
    private val stores: Stores,
    private val captures: CaptureController,
    private val authors: AuthorsController,
    private val items: ItemsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized author the site's author [key] is bound to; null of one the site keeps not. */
    private fun authorOf(source: String, key: String): Long? =
        stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key]

    /**
     * The card of the author of the site, a row a fact: whether the site has the account "known", its "accounts"
     * ("<key> of <site>", in the card's order), the "works of <account>", what "<account> merged by" ("nothing", "the
     * user", "the model <name>", "the name", "the place the page of <name> of <site> lists"), the "rest of the works"
     * of none of the pairs said one ("<work> of <site>").
     */
    @Then("the author {string} of {string} shows:")
    fun shows(key: String, source: String, rows: DataTable) {
        val card = authorOf(source, key)?.let { authors.getAuthor(stores.typeOf(source).id, it).body!! }
        // Known: the card of an author lists the account
        val known = card?.sites?.any { it.source == source && it.author == key } == true
        val facts = if (known) facts(card!!) else mapOf("known" to "no")
        rows.asLists().forEach { (fact, value) ->
            assertEquals(value.orEmpty(), facts[fact] ?: error("no fact \"$fact\" of an author: $facts"), fact)
        }
    }

    private fun facts(author: AuthorSide): Map<String, String> {
        val accounts = author.sites.map { "${it.author} of ${it.source}" to it }
        return mapOf(
            "known" to "yes",
            "accounts" to accounts.joinToString(", ") { it.first },
            "rest of the works" to
                author.rest
                    .map { "${stores.source(it.source)!!.items.find(it.item)!!.siteId} of ${it.source}" }
                    .sorted()
                    .joinToString(", "),
        ) +
            accounts.associate { (named, site) -> "works of $named" to "${site.works}" } +
            accounts.associate { (named, site) -> "$named merged by" to mergedBy(site.mergedBy) }
    }

    private fun mergedBy(merged: AuthorMergedBy?): String =
        when (merged?.by) {
            null -> "nothing"
            AuthorMergedBy.By.USER -> merged.saidBy?.let { "the model $it" } ?: "the user"
            AuthorMergedBy.By.NAME -> "the name"
            AuthorMergedBy.By.PLACE -> "the place the page of ${merged.owner?.name} of ${merged.owner?.source} lists"
        }

    /**
     * The author's page on the site, sent as the extension sends it, listing the places [places] by ", ": none of an
     * empty list.
     */
    @When("the page of the author {string} of {string} lists the places {string}")
    fun places(key: String, source: String, places: String) {
        val page = SitePage(mapOf("places" to places.split(", ").filter { it.isNotEmpty() }.joinToString(",")))
        val answer = captures.capturePage(CaptureRequest("https://$source.example/author/$key", page.html())).body!!
        assertEquals(source, answer.source, "the page of $key read by $source")
    }

    @When("the user takes the author {string} of {string} out of its author")
    fun takenOut(key: String, source: String) {
        authors.takeOutSiteAuthor(authorOf(source, key)!!, source, key)
    }

    /** The authors the screen of the work shows its site gives it, by their keys. */
    @Then("the work {string} of {string} is by the site's authors {string}")
    fun by(work: String, source: String, keys: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        val shown = facets.single { it.facet == Books.AUTHOR.key }.propertyValues.filter { it.inferred != true }
        assertEquals(keys.split(", "), shown.map { it.key }.sorted())
    }
}
