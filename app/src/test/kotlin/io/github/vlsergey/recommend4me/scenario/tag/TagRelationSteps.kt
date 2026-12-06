package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The tags put above and under one another, as the screen of a tag tells them: a tag under another through a third
 * marked so among the alike, hidden by its filter, never said of the two themselves; a tag put under one it is above
 * refused, what was said of the two before left as it was. The tags put under others by [TagSteps], taken back after
 * the scenario.
 */
class TagRelationSteps(private val stores: Stores, private val tags: TagsController) {
    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    /** The tags alike the tag, of the [hidden] relations hidden, the normalized ones alone. */
    private fun alike(tag: String, hidden: List<TagRelation>?) =
        tags.listSimilarTags(tag, null, 0, LISTED, null, hidden).body!!.tags.filter { it.site == null }

    @Then("putting the tag {string} of {string} under its tag {string} is refused: it is above it")
    fun above(child: String, source: String, parent: String) {
        val request = TagRelationRequest(tagOf(source, parent), tagOf(source, child), TagRelation.CHILD)
        assertEquals(Refusal.TAG_ABOVE, assertFailsWith<Refused> { tags.relateTags(request) }.refusal)
    }

    @Then("the tag {string} of {string} is under its tag {string}")
    fun under(child: String, source: String, parent: String) =
        assertTrue(tagOf(source, parent) in tags.getTag(tagOf(source, child)).body!!.parents.map { it.key })

    /** Among the tags alike the tag of the site's [name], that of its [other] in the [relation] to it. */
    @Then("among the tags alike its {string} of {string}, its {string} is {word}")
    fun related(name: String, source: String, other: String, relation: String) =
        assertEquals(
            TagRelation.valueOf(relation.uppercase()),
            alike(tagOf(source, name), null).single { it.tag.key == tagOf(source, other) }.relation,
        )

    @Then(
        "among the tags alike its {string} of {string} but the descendants and the ancestors, {string} is not, " +
            "{string} is"
    )
    fun filtered(name: String, source: String, hidden: String, shown: String) {
        val listed = alike(tagOf(source, name), listOf(TagRelation.DESCENDANT, TagRelation.ANCESTOR)).map { it.tag.key }
        assertTrue(tagOf(source, hidden) !in listed && tagOf(source, shown) in listed, "$listed")
    }

    @Then("saying its tag {string} of {string} is above its {string} through others is refused")
    fun through(name: String, source: String, other: String) {
        val request = TagRelationRequest(tagOf(source, name), tagOf(source, other), TagRelation.DESCENDANT)
        assertEquals(Refusal.TAG_THROUGH, assertFailsWith<Refused> { tags.relateTags(request) }.refusal)
    }

    private companion object {
        /** The tags alike listed at once. */
        const val LISTED = 500
    }
}
