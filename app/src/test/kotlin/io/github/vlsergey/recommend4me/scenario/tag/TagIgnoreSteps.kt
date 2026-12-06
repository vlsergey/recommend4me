package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagIgnoredRequest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.model.CatalogueReader
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A tag ignored: kept with the work and found by the filter of the tags, never read by the model of the grades, never
 * offered to mark — not among a work's more values, not found to add —; taken back, all as it was.
 */
class TagIgnoreSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val items: ItemsController,
    private val search: SearchController,
    private val suggestions: SuggestionsController,
    private val reader: CatalogueReader,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    /** Whether the model of the grades reads the tag of the work among its features. */
    private fun read(work: String, source: String, name: String) =
        "facet:$TAGS:${tagOf(source, name)}" in
            reader.item(stores.typeOf(source), ItemKey(source, idOf(source, work)))!!.categorical

    @Then("the model of the grades reads of the work {string} of {string} its tag {string}")
    fun reads(work: String, source: String, name: String) = assertTrue(read(work, source, name))

    @Then("the model of the grades reads not of the work {string} of {string} its tag {string}")
    fun readsNot(work: String, source: String, name: String) = assertTrue(!read(work, source, name))

    @When("the user ignores the tag of the site's {string} of {string}")
    fun ignores(name: String, source: String) =
        assertTrue(tags.ignoreTag(TagIgnoredRequest(tagOf(source, name), true)).body!!.ignored)

    @When("the user takes back that the tag of the site's {string} of {string} is ignored")
    fun heeds(name: String, source: String) =
        assertTrue(!tags.ignoreTag(TagIgnoredRequest(tagOf(source, name), false)).body!!.ignored)

    @Then("the tags ignored are the tag of the site's {string} of {string} alone")
    fun ignored(name: String, source: String) {
        val key = tagOf(source, name)
        assertEquals(listOf(key), tags.listTags(null, null, null, true, 0, PAGE).body!!.tags.map { it.key })
        assertTrue(tags.listTags(null, null, null, false, 0, PAGE).body!!.tags.none { it.key == key })
    }

    @Then("the work {string} of {string} shows the tag of its {string}")
    fun shown(work: String, source: String, name: String) {
        val values = items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }
        assertTrue(values.propertyValues.any { it.key == tagOf(source, name) })
    }

    @Then("the more tags of the work {string} of {string} offer not the tag of its {string}")
    fun notOffered(work: String, source: String, name: String) {
        val more = suggestions.getCandidates(source, idOf(source, work), TAGS, null, null).body!!.map { it.key }
        assertTrue(tagOf(source, name) !in more, "$more")
    }

    @Then("the more values of the field {string} of the work {string} of {string} are refused: no such field")
    fun noField(facet: String, work: String, source: String) =
        assertNotFound(Refusal.NO_FIELD) { suggestions.getCandidates(source, idOf(source, work), facet, null, null) }

    @Then("the tags of {string} to add found by {string} or listed are without the tag of its {string}")
    fun notFound(source: String, piece: String, name: String) {
        val key = tagOf(source, name)
        assertTrue(search.listFacetValues(source, TAGS, piece, FOUND).body!!.none { it.key == key })
        assertTrue(search.listFacetValues(source, TAGS, null, LISTED).body!!.none { it.key == key })
    }

    @Then("the tags of {string} to add found by {string} include the tag of its {string}")
    fun found(source: String, piece: String, name: String) =
        assertTrue(search.listFacetValues(source, TAGS, piece, FOUND).body!!.any { it.key == tagOf(source, name) })

    private companion object {
        const val TAGS = "tags"
        const val PAGE = 1000
        const val FOUND = 10
        const val LISTED = 500
    }
}
