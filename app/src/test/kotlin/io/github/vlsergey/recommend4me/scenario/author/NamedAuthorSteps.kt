package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorMergedBy
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * An author a site gave by the name alone — a dump, under the prefix the source says of such keys ("name:") — is one
 * with the author of that name the site's page gives a key of, as an author or as a beta: merged into its normalized
 * author as soon as the page comes, marked as merged by the name; a name no key has stays. A value given by its name is
 * given the key a page gives the name, on every work of it, in the background.
 */
class NamedAuthorSteps(private val stores: Stores, private val authors: AuthorsController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized author the site's author [key] is bound to. */
    private fun authorOf(source: String, key: String): Long =
        stores.typeOf(source).authors.bindingsOf(source, listOf(key)).getValue(key)

    /**
     * The site's page of the work gives its authors [authors] ("<key>=<name>", comma-separated), the background not run
     * yet.
     */
    @When("the site's page of the work {string} of {string} gives its authors {string}")
    fun authors(work: String, source: String, authors: String) {
        val values = authors.split(", ").map { it.split('=').let { (key, name) -> FacetValue(key, name) } }
        stores.source(source)!!.items.setFacet(idOf(source, work), Books.AUTHOR.key, values)
    }

    /** Of the site's authors [keys], those its dictionary of the authors keeps: one by the name keyed is gone. */
    @Then("of the authors {string} of {string} the site keeps {string}")
    fun kept(keys: String, source: String, kept: String) =
        assertEquals(
            kept.split(", ").toSet(),
            stores.source(source)!!.authors.bindingsOf(source, keys.split(", ")).keys,
        )

    /** The site's page of the work names its beta: a person of the site, no author of the work. */
    @When("the site's page of the work {string} of {string} names its beta {string} named {string}")
    fun beta(work: String, source: String, key: String, name: String) =
        stores.source(source)!!.items.setFacet(idOf(source, work), BETA, listOf(FacetValue(key, name)))

    @Then("the author {string} of {string} is the author {string}")
    fun same(key: String, source: String, other: String) = assertEquals(authorOf(source, other), authorOf(source, key))

    @Then("the author {string} of {string} is not the author {string}")
    fun other(key: String, source: String, other: String) =
        assertNotEquals(authorOf(source, other), authorOf(source, key))

    /** The site's author [key] shown on the screen of the normalized author [into] as merged into it by its name. */
    @Then("the author {string} of {string} is merged into the author {string} by the name")
    fun mergedByName(key: String, source: String, into: String) {
        val type = stores.typeOf(source).id
        val site = authors.getAuthor(type, authorOf(source, into)).body!!.sites.single { it.author == key }
        assertEquals(AuthorMergedBy.By.NAME, site.mergedBy!!.by)
    }

    @Then("the work {string} of {string} is by the site's authors {string}")
    fun by(work: String, source: String, keys: String) {
        val id = idOf(source, work)
        assertEquals(
            keys.split(", "),
            stores.source(source)!!.items.facetsOf(listOf(id)).getValue(id)[Books.AUTHOR.key],
        )
    }

    private companion object {
        /** The site's facet of a work's betas. */
        const val BETA = "beta"
    }
}
