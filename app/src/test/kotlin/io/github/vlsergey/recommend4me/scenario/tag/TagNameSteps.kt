package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CatalogueEntryRef
import io.github.vlsergey.recommend4me.api.model.EntryValueRef
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.TagAnswer
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.correction.TagAnswersController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A tag added to a work by its name: one of that name found, any case — the other scenarios' sites have theirs too, in
 * the one application of the tests —, a new one a new tag of that name; found by a piece of its name first, the others
 * the field lacks to make the number by the meaning of theirs, each once; no tag going by the name typed, the entries
 * of the catalogue after the tags, given one the tag made of it, named by its label and bound to it.
 */
class TagNameSteps(
    private val stores: Stores,
    private val tagAnswers: TagAnswersController,
    private val items: ItemsController,
    private val search: SearchController,
    private val tags: TagsController,
    private val catalogues: TagCataloguesController,
) {
    /** The tag made of a catalogue's entry last. */
    private lateinit var made: String

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    private fun add(source: String, work: String, answer: TagAnswer) =
        tagAnswers.answerTag(source, idOf(source, work), answer).body!!

    /** The tag the work is given is one the screen of the tags listed by the name before, of any case. */
    @When("the user adds to the work {string} of {string} the tag named {string}, a tag of that name, none made")
    fun addedExisting(work: String, source: String, name: String) {
        val listed = tags.listTags(name, null, null, null, null, null, 0, LISTED).body!!.tags
        val named = listed.filter { it.name.equals(name, ignoreCase = true) }
        val given = add(source, work, TagAnswer(added = true, name = name)).key
        assertTrue(named.any { it.key == given }, "$given among $named")
    }

    /** The tags the work is said to have — added, or confirmed where the model gave them too. */
    @Then("the work {string} of {string} is said to have its tag {string} and the tags named {string}")
    fun said(work: String, source: String, own: String, names: String) {
        val values = items.getItemFacets(source, idOf(source, work)).body!!.single { it.facet == TAGS }.propertyValues
        val yes = values.filter { it.corrected in YES }
        val named = names.split(", ").map { name -> yes.single { it.name.equals(name, ignoreCase = true) }.key }
        assertEquals((named + tagOf(source, own)).toSet(), yes.map { it.key }.toSet())
    }

    @Then("the tags of {string} found by {string} begin with the one named {string}, each once")
    fun foundFirst(source: String, piece: String, name: String) {
        val found = search.listFacetValues(source, TAGS, piece, PAGE).body!!
        assertTrue(found.first().name.equals(name, ignoreCase = true), "found $found")
        assertEquals(found.map { it.key }.distinct(), found.map { it.key })
    }

    @Then("the tags of {string} found by {string} offer the entry {string} of {string}")
    fun entryOffered(source: String, piece: String, entry: String, catalogue: String) {
        val offered = search.listFacetValues(source, TAGS, piece, PAGE).body!!.mapNotNull { it.ref as? EntryValueRef }
        assertEquals(listOf(catalogue to entry), offered.map { it.entry.catalogue to it.entry.entry })
    }

    @Then("the tags of {string} found by {string} offer no entry")
    fun noEntry(source: String, piece: String) =
        assertTrue(search.listFacetValues(source, TAGS, piece, PAGE).body!!.none { it.ref is EntryValueRef })

    /** Given an entry, the tag made of it: the same tag given it again. */
    @When("the user adds to the work {string} of {string} the tag of the entry {string} of {string}")
    fun addedEntry(work: String, source: String, entry: String, catalogue: String) {
        val key = add(source, work, TagAnswer(added = true, entry = CatalogueEntryRef(catalogue, entry))).key
        if (::made.isInitialized) assertEquals(made, key)
        made = key
    }

    @Then("that tag is named {string}, bound to the entry {string}")
    fun madeOf(name: String, entry: String) {
        val tag = tags.getTag(made).body!!
        assertEquals(name to listOf(entry), tag.name to tag.catalogueEntries.map { it.entry })
    }

    /** As it was: the entry the other scenarios'. */
    @When("the user takes that tag back of the work {string} of {string} and off the entry {string} of {string}")
    fun takenBack(work: String, source: String, entry: String, catalogue: String) {
        tagAnswers.unanswerTag(source, idOf(source, work), made.toLong())
        catalogues.bindTagEntry(TagEntryRequest(made, catalogue, entry, false))
    }

    private companion object {
        const val TAGS = "tags"
        const val PAGE = 10

        /** The tags of a name listed at most: of every scenario of the one application of the tests. */
        const val LISTED = 100
        val YES = setOf(FacetValueInfo.Corrected.ADDED, FacetValueInfo.Corrected.CONFIRMED)
    }
}
