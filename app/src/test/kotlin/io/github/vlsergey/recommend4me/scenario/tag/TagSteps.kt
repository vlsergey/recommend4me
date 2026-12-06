package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.TagIgnoredRequest
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The normalized tags as the user handles them: one ignored on the screen of the tags — it stays with its works, the
 * model reads it no more —, one put under another, a work's tag answered on; the ignoring and the tags put under others
 * taken back after the scenario.
 */
class TagSteps(
    private val tags: TagsController,
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val marking: MarkingController,
    private val items: ItemsController,
    private val background: HeldBackground,
) {
    /** The keys of the tags the scenario ignored: no longer ignored after it. */
    private val ignored = ArrayList<String>()

    /** The tags the scenario put under others, by the key above and the key under: apart again after it. */
    private val related = ArrayList<Pair<String, String>>()

    /** The tag named [name] — any case: a tag is named as its first variant, its first letter a capital — ignored. */
    @When("the user ignores the tag {string}")
    fun ignores(name: String) {
        val tag =
            tags.listTags(name, null, null, null, 0, LISTED).body!!.tags.single {
                it.name.equals(name, ignoreCase = true)
            }
        tags.ignoreTag(TagIgnoredRequest(tag.key, true))
        ignored += tag.key
    }

    /** A work the site's page gives with the site's tags [names], comma-separated. */
    @Given("the site {string} has the work {string} titled {string} of the tags {string}")
    fun workOfTags(source: String, work: String, title: String, names: String) {
        captures.capturePage(CaptureRequest("https://$source.example/work/$work", "$work|$title|$names|A tale||"))
        background.run()
    }

    /** The normalized tag of the site's tag [child] put under the one of its tag [parent], as a tag's screen does. */
    @Given("the user puts the tag {string} of {string} under its tag {string}")
    fun under(child: String, source: String, parent: String) {
        val above = tagOf(source, parent)
        val under = tagOf(source, child)
        tags.relateTags(TagRelationRequest(above, under, TagRelation.CHILD))
        related += above to under
    }

    /** The two tags apart again, as a tag's screen does. */
    @When("the user takes the tag {string} of {string} from under its tag {string}")
    fun apart(child: String, source: String, parent: String) {
        val above = tagOf(source, parent)
        val under = tagOf(source, child)
        tags.relateTags(TagRelationRequest(above, under, TagRelation.NONE))
        related -= above to under
    }

    @When("the user says the work {string} of {string} has not its tag {string}")
    fun saysNot(work: String, source: String, name: String) {
        val answer = FacetCorrection(TAGS, added = false, key = tagOf(source, name))
        corrections.correctFacet(source, idOf(source, work), answer)
    }

    @When("the user says the work {string} of {string} has its tag {string}")
    fun says(work: String, source: String, name: String) {
        val answer = FacetCorrection(TAGS, added = true, key = tagOf(source, name))
        corrections.correctFacet(source, idOf(source, work), answer)
    }

    /** The work's tag [name] as its card shows it: by a tag under it, its yes and no its own. */
    @Then("the work {string} of {string} has its tag {string} by a tag under it, answered on by itself")
    fun impliedAnswered(work: String, source: String, name: String) {
        val tag = shownTag(work, source, name)
        assertEquals(listOf(true, null, null), listOf(tag?.implied, tag?.impliedByAnswer, tag?.corrected), "$tag")
    }

    /** The work's tag [name] as its card shows it: by a tag under it the user said the work has, no answer its own. */
    @Then("the work {string} of {string} has its tag {string} by a tag under it, not answered on by itself")
    fun impliedHeld(work: String, source: String, name: String) {
        val tag = shownTag(work, source, name)
        assertEquals(listOf(true, true, null), listOf(tag?.implied, tag?.impliedByAnswer, tag?.corrected), "$tag")
    }

    @Then("the work {string} of {string} is shown without its tag {string}")
    fun shownWithout(work: String, source: String, name: String) {
        assertEquals(null, shownTag(work, source, name))
    }

    /** The work's tag [name] as its card shows it; null of one not shown. */
    private fun shownTag(work: String, source: String, name: String): FacetValueInfo? {
        val key = tagOf(source, name)
        val tags = items.getItem(source, idOf(source, work)).body!!.allFacets.singleOrNull { it.facet == TAGS }
        return tags?.propertyValues?.singleOrNull { it.key == key }
    }

    /**
     * The tag [name] confirmed of the work — by its field and by the marking alike — refused, naming the tag [above]
     * the work was said not to have.
     */
    @Then("confirming the tag {string} of the work {string} of {string} is refused, said not to have the tag {string}")
    fun confirmingRefused(name: String, work: String, source: String, above: String) {
        val id = idOf(source, work)
        val key = tagOf(source, name)
        val byField =
            assertFailsWith<Refused> {
                corrections.correctFacet(source, id, FacetCorrection(TAGS, added = true, key = key))
            }
        val byMarking =
            assertFailsWith<Refused> { marking.answerMarking(MarkAnswer(source, id, TAGS, key, MarkVerdict.YES)) }
        listOf(byField, byMarking).forEach {
            assertEquals(
                listOf(Refusal.TAG_UNDER_REJECTED.name, above.lowercase()),
                listOf(it.refusal.name, it.params["tag"]?.lowercase()),
                "${it.message}",
            )
        }
    }

    /**
     * The tag above given by the tag under it the user said — or by the model itself —, shown before it, not offered.
     */
    @Then("the work {string} of {string} has its tag {string} by its {string} or likely, not offered, shown before it")
    fun byChild(work: String, source: String, name: String, child: String) {
        val parent = assertNotNull(shownTag(work, source, name))
        assertTrue(parent.implied == true || (parent.chance ?: 0.0) > EVEN, "$name of $work $parent")
        assertTrue(parent.offered != true, "$name of $work $parent")
        val shown = items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }
        val order = shown.propertyValues.map { it.key }
        assertTrue(order.indexOf(tagOf(source, name)) < order.indexOf(tagOf(source, child)), "the order $order")
    }

    /** The tag above a tag under it the user said the work has is not taken away: the work has it by the other. */
    @Then("saying the work {string} of {string} has not its tag {string} is refused: a tag under it said")
    fun impliedRefused(work: String, source: String, name: String) {
        val answer = FacetCorrection(TAGS, added = false, key = tagOf(source, name))
        val refused = assertFailsWith<Refused> { corrections.correctFacet(source, idOf(source, work), answer) }
        assertEquals(Refusal.TAG_IMPLIED, refused.refusal)
    }

    @When("the user takes back the word on its tag {string} of the work {string} of {string}")
    fun takesBack(name: String, work: String, source: String) {
        corrections.uncorrectFacet(source, idOf(source, work), TAGS, tagOf(source, name))
    }

    @Then("the work {string} of {string} shows its tag {string} taken away")
    fun takenAway(work: String, source: String, name: String) =
        assertEquals(FacetValueInfo.Corrected.REMOVED, shownTag(work, source, name)?.corrected)

    @After
    fun takenBack() {
        ignored.forEach { tags.ignoreTag(TagIgnoredRequest(it, false)) }
        ignored.clear()
        related.forEach { (above, under) -> tags.relateTags(TagRelationRequest(above, under, TagRelation.NONE)) }
        related.clear()
    }

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized tag the site's tag [name] is bound to. */
    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    private companion object {
        /** The tags found by a name asked for at most: the one of the scenario among them. */
        const val LISTED = 20

        /** The facet of a work's tags. */
        const val TAGS = "tags"

        /** A chance above even. */
        const val EVEN = 0.5
    }
}
