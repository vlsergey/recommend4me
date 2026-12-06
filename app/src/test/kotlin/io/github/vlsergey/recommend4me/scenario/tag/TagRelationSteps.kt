package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.SimilarTag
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

    /**
     * The tags alike the tag, the likest to [named] first, of the [hidden] relations hidden, the normalized ones alone:
     * every page of them, however many tags the application of the tests holds — a tag of no vector yet, alike none,
     * comes last, past the first page in CI.
     */
    private fun alike(tag: String, named: String, hidden: List<TagRelation>?): List<SimilarTag> {
        val read = ArrayList<SimilarTag>()
        do {
            val page = tags.listSimilarTags(tag, named, read.size, LISTED, null, hidden).body!!
            read += page.tags
        } while (page.tags.isNotEmpty() && read.size < page.total)
        return read.filter { it.site == null }
    }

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
            alike(tagOf(source, name), other, null).single { it.tag.key == tagOf(source, other) }.relation,
        )

    @Then(
        "among the tags alike its {string} of {string} but the descendants and the ancestors, {string} is not, " +
            "{string} is"
    )
    fun filtered(name: String, source: String, hidden: String, shown: String) {
        val far = listOf(TagRelation.DESCENDANT, TagRelation.ANCESTOR)
        val hiddenListed = alike(tagOf(source, name), hidden, far).map { it.tag.key }
        val shownListed = alike(tagOf(source, name), shown, far).map { it.tag.key }
        assertTrue(tagOf(source, hidden) !in hiddenListed && tagOf(source, shown) in shownListed, "$shownListed")
    }

    @Then("saying its tag {string} of {string} is above its {string} through others is refused")
    fun through(name: String, source: String, other: String) {
        val request = TagRelationRequest(tagOf(source, name), tagOf(source, other), TagRelation.DESCENDANT)
        assertEquals(Refusal.TAG_THROUGH, assertFailsWith<Refused> { tags.relateTags(request) }.refusal)
    }

    /** What the tag [other] is to the tag [name], as a tag's screen says it: parent, child, different, merged, none. */
    @When("the user relates to the tag {string} of {string} its {string} as {word}")
    fun relates(name: String, source: String, other: String, relation: String) {
        tags.relateTags(
            TagRelationRequest(tagOf(source, name), tagOf(source, other), TagRelation.valueOf(relation.uppercase()))
        )
    }

    /** Every row alike the tag: of the tags and of the sites' tags, of every tag of the application of the tests. */
    private fun rows(tag: String, query: String? = null, hidden: List<TagRelation>? = null) =
        tags.listSimilarTags(tag, query, 0, EVERY, null, hidden).body!!

    /** Offered alike, nothing merged by itself: the other tag a row of its own, its site's tag the one of the tag's. */
    @Then(
        "among the tags alike its {string} of {string} searched by {string}, its {string} is listed, of its own " +
            "site's tags {string} alone"
    )
    fun listed(name: String, source: String, query: String, other: String, own: String) {
        val similar = rows(tagOf(source, name), query).tags
        assertTrue(
            similar.any { it.tag.key == tagOf(source, other) && it.site == null },
            "${similar.map { it.tag.key }}",
        )
        assertEquals(own.split(", "), similar.filter { it.site != null }.map { it.site!!.tag })
    }

    @Then("among the tags alike its {string} of {string}, its site's tags {string} are merged rows")
    fun mergedRows(name: String, source: String, sites: String) {
        val siteRows = rows(tagOf(source, name)).tags.filter { it.site != null }
        assertEquals(sites.split(", ").toSet(), siteRows.map { it.site!!.tag }.toSet())
        assertTrue(siteRows.all { it.relation == TagRelation.MERGED }, "$siteRows")
    }

    /** The rows of a relation hidden on the server, the total without them. */
    @Then("the tags alike its {string} of {string} but those told apart are one fewer, none told apart")
    fun apartHidden(name: String, source: String) {
        val all = rows(tagOf(source, name))
        val shown = rows(tagOf(source, name), hidden = listOf(TagRelation.DIFFERENT))
        assertTrue(shown.tags.none { it.relation == TagRelation.DIFFERENT }, "${shown.tags.map { it.relation }}")
        assertEquals(all.total - 1, shown.total)
    }

    /** A page at a time: the pages one after another are the whole table. */
    @Then("the tags alike its {string} of {string} read a row at a time are the same rows")
    fun paged(name: String, source: String) {
        val tag = tagOf(source, name)
        val all = rows(tag)
        val paged = (0 until all.total).flatMap { tags.listSimilarTags(tag, null, it, 1, null, null).body!!.tags }
        assertEquals(all.tags.map { it.tag.key to it.site?.tag }, paged.map { it.tag.key to it.site?.tag })
    }

    /** Searched for: alike the text, not the tag — all the rows, in another order. */
    @Then("the tags alike its {string} of {string} searched by {string} are as many, the likest first")
    fun searched(name: String, source: String, query: String) {
        val tag = tagOf(source, name)
        val found = rows(tag, query)
        assertEquals(rows(tag).total, found.total)
        assertTrue(found.tags.zipWithNext().all { (a, b) -> a.similarity >= b.similarity }, "the likest first")
    }

    private companion object {
        /** The tags alike listed at once. */
        const val LISTED = 500

        /** Every row alike a tag: of every tag of the one application of the tests. */
        const val EVERY = 1000
    }
}
