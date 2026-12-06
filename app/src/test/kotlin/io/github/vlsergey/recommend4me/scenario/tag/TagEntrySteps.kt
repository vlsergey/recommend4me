package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRule
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A tag bound to entries of a catalogue the user found: named by the label of the one bound first in the user's first
 * language, found by any name of its entries, filtered by what it comes from, described by its site's page first and
 * then by every entry; unbound, named by the sites again. Bound while the catalogue is silent of what an entry is a
 * kind of: bound all the same, what it is a kind of read as the application starts again.
 */
class TagEntrySteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val catalogues: TagCataloguesController,
    private val catalogue: SitePlugins.FakeCatalogue,
) {
    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    @Then("the entries of the catalogues found by {string} are {string} of {string}, of no tag")
    fun found(query: String, entry: String, of: String) {
        val entries = catalogues.findTagEntries(query).body!!
        assertEquals(
            listOf(Triple(of, entry, emptyList<String>())),
            entries.map { Triple(it.catalogue, it.entry, it.tags.map { t -> t.key }) },
        )
    }

    @Then(
        "the entries of the catalogues found by {string} are of the tag of the site's {string} of {string} named " +
            "{string}"
    )
    fun foundOfTag(query: String, name: String, source: String, shown: String) =
        assertEquals(
            listOf(tagOf(source, name) to shown),
            catalogues.findTagEntries(query).body!!.single().tags.map { it.key to it.name },
        )

    @When("the user binds the tag of the site's {string} of {string} to the entry {string} of {string}")
    fun binds(name: String, source: String, entry: String, of: String) {
        catalogues.bindTagEntry(TagEntryRequest(tagOf(source, name), of, entry, true))
    }

    @When("the user unbinds the tag of the site's {string} of {string} from the entry {string} of {string}")
    fun unbinds(name: String, source: String, entry: String, of: String) {
        catalogues.bindTagEntry(TagEntryRequest(tagOf(source, name), of, entry, false))
    }

    /** Bound while the catalogue answers nothing of what the entry is a kind of. */
    @When(
        "the user binds the tag of the site's {string} of {string} to the entry {string} of {string} while the " +
            "catalogue is silent of what it is a kind of"
    )
    fun bindsSilent(name: String, source: String, entry: String, of: String) {
        catalogue.silent = true
        try {
            binds(name, source, entry, of)
        } finally {
            catalogue.silent = false
        }
    }

    @Then("the tag of the site's {string} of {string} is bound to the entry {string} named {string}")
    fun boundNamed(name: String, source: String, entry: String, names: String) {
        val bound = tags.getTag(tagOf(source, name)).body!!.catalogueEntries.single()
        assertEquals(entry to names.split(", ").toSet(), bound.entry to bound.names.toSet())
    }

    @Then("the tag of the site's {string} of {string} is bound to the entries {string}, named {string}")
    fun boundTo(name: String, source: String, entries: String, shown: String) {
        val tag = tags.getTag(tagOf(source, name)).body!!
        assertEquals(entries.split(", ") to shown, tag.catalogueEntries.map { it.entry } to tag.name)
    }

    /** Unbound, the sites' names again: neither the user's nor a catalogue's. */
    @Then("the tag of the site's {string} of {string} is bound to no entry, named by the sites")
    fun unbound(name: String, source: String) {
        val tag = tags.getTag(tagOf(source, name)).body!!
        assertEquals(emptyList(), tag.catalogueEntries)
        assertTrue(tag.rule !in setOf(TagNameRule.EXPLICIT, TagNameRule.CATALOGUE), "${tag.rule}")
    }

    /** Read again from the card: the same entries. */
    @Then("the entries of the tag of the site's {string} of {string} read again are {string}")
    fun readAgain(name: String, source: String, entries: String) =
        assertEquals(
            entries.split(", "),
            catalogues.refreshTagEntries(tagOf(source, name)).body!!.catalogueEntries.map { it.entry },
        )

    /** Of every site of the one application of the tests that has tags: [sources] among them. */
    @Then(
        "the tags of the catalogue {string} are the tag of the site's {string} of {string} alone, of the sources " +
            "{string} among others"
    )
    fun ofCatalogue(of: String, name: String, source: String, sources: String) {
        val listed = tags.listTags(null, listOf(of), null, null, 0, PAGE).body!!
        assertTrue(listed.sources.containsAll(sources.split(", ")), "${listed.sources}")
        assertEquals(listOf(tagOf(source, name)), listed.tags.map { it.key })
    }

    @Then("the tags of the site {string} bound to no entry of {string} are without the tag of its {string}")
    fun withoutCatalogue(source: String, of: String, name: String) =
        assertTrue(
            tags.listTags(null, listOf(source), listOf(of), null, 0, PAGE).body!!.tags.none {
                it.key == tagOf(source, name)
            }
        )

    @Then("the tags of the site {string} include the tag of its {string}")
    fun ofSite(source: String, name: String) =
        assertTrue(
            tags.listTags(null, listOf(source), null, null, 0, PAGE).body!!.tags.any { it.key == tagOf(source, name) }
        )

    /** The site's page of its tag describes it so. */
    @Given("the site {string} describes its tag {string} as {string}")
    fun describes(source: String, name: String, text: String) =
        stores.source(source)!!.items.describeFacetValues(Books.TAG.key, mapOf(name to text))

    /** [told]: "<origin>: <text>" by "; ", the site's page's first, then of each entry. */
    @Then("the tag of the site's {string} of {string} is described {string}")
    fun described(name: String, source: String, told: String) =
        assertEquals(
            told.split("; ").map { it.split(": ").let { (o, t) -> o to t } },
            tags.getTag(tagOf(source, name)).body!!.descriptions.map { it.origin to it.text },
        )

    private companion object {
        /** Every tag of the one application of the tests. */
        const val PAGE = 1000
    }
}
