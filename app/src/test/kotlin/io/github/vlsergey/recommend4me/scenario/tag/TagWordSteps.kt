package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.TagBindingRequest
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * What a site says of its tags between them, of a tag's own page: its synonyms, the tags right above and under it —
 * done in the queue on the normalized tags; and the user's word on them, a page read again undoing none of it.
 */
class TagWordSteps(
    private val captures: CaptureController,
    private val tags: TagsController,
    private val stores: Stores,
) {
    /** The normalized tags the site's tags were of when the scenario noted them, by the site's tags. */
    private val noted = HashMap<String, String>()

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.type("books")!!.tags.bindingsOf(source, listOf(name)).getValue(name))

    private fun parentsOf(tag: String) = tags.getTag(tag).body!!.parents.map { it.key }.toSet()

    private fun listed(names: String) = names.split(", ").filter { it.isNotEmpty() }.joinToString(",")

    @When(
        "the site {string} sends the page of its tag {string}: its synonyms {string}, above it {string}, " +
            "under it {string}"
    )
    fun tagPage(source: String, key: String, synonyms: String, parents: String, children: String) {
        val page = listOf(synonyms, parents, children).joinToString("|") { listed(it) }
        captures.capturePage(CaptureRequest("https://$source.example/words/tag/$key", page))
    }

    /** The tags of the site's two tags noted: two, each a tag of its own. */
    @Then("the site's tags {string} and {string} of {string} are of two tags, noted")
    fun two(one: String, other: String, source: String) {
        noted[one] = tagOf(source, one)
        noted[other] = tagOf(source, other)
        assertNotEquals(noted[one], noted[other])
    }

    @Then("the site's tag {string} of {string} is of the tag of its {string}")
    fun same(name: String, source: String, other: String) = assertEquals(tagOf(source, other), tagOf(source, name))

    /** The tag noted of the site's tag [name] gone: merged into another. */
    @Then("the tag noted of the site's {string} is gone")
    fun gone(name: String) = assertNotFound(Refusal.NO_SUCH_TAG) { tags.getTag(noted.getValue(name)) }

    @Then("the tag of the site's {string} of {string} is right under the tag of its {string} alone")
    fun under(name: String, source: String, parent: String) =
        assertEquals(setOf(tagOf(source, parent)), parentsOf(tagOf(source, name)))

    @Then("the tag of the site's {string} of {string} is under no tag")
    fun underNone(name: String, source: String) = assertTrue(parentsOf(tagOf(source, name)).isEmpty())

    /** The site's tag taken out of the normalized tag it is of, a tag of its own made of it, noted. */
    @When("the user takes the site's tag {string} of {string} out of its tag")
    fun takenOut(name: String, source: String) {
        val before = tagOf(source, name)
        tags.bindSiteTag(TagBindingRequest(source, name))
        noted[name] = tagOf(source, name)
        assertNotEquals(before, noted[name])
    }

    @When("the user takes the tag of the site's {string} of {string} from under the tag of its {string}")
    fun fromUnder(name: String, source: String, parent: String) {
        tags.relateTags(TagRelationRequest(tagOf(source, parent), tagOf(source, name), TagRelation.NONE))
    }

    @Then("the site's tag {string} of {string} is of the tag noted of it")
    fun stays(name: String, source: String) = assertEquals(noted.getValue(name), tagOf(source, name))
}
