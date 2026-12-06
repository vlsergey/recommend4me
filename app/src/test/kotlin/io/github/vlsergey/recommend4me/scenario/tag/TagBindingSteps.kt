package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.TagBindingRequest
import io.github.vlsergey.recommend4me.api.model.TagKeptOutRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRule
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A site's tags bound to the normalized tags: each to one of its own name as it is read, a synonym the site names to
 * the tag of the site's tag it names; merged, the site's tags of the other the kept one's, each counted of its own
 * works; a site's tag taken out to a new tag, or bound to another; a tag named by its sites' names — the liked work's
 * first —, by the user, never by its id; a tag the user makes up on a work by its name; a tag that keeps its works out.
 */
class TagBindingSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val corrections: CorrectionsController,
    private val items: ItemsController,
    private val search: SearchController,
) {
    /** The tag the user made up last. */
    private var madeUp: String? = null

    /** The tag each site's tag bound to another left: the site and its tag to the tag's key. */
    private val left = HashMap<Pair<String, String>, String>()

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized tag the site's tag [name] is bound to; null of one bound to none. */
    private fun boundOf(source: String, name: String) =
        stores.typeOf(source).tags.bindingsOf(source, listOf(name))[name]?.let(TagRepository::key)

    private fun tagOf(source: String, name: String) = assertNotNull(boundOf(source, name), "$name of $source")

    private fun info(source: String, name: String) = tags.getTag(tagOf(source, name)).body!!

    @Then("the site's tag {string} of {string} is bound to no tag")
    fun unbound(name: String, source: String) = assertNull(boundOf(source, name))

    @Then("the site's tags {string} of {string} are bound each to a tag of its own")
    fun ownTags(names: String, source: String) {
        val bound = names.split(", ").map { tagOf(source, it) }
        assertEquals(bound.size, bound.toSet().size)
    }

    @Then("the site's tag {string} of {string} is bound to the tag of its {string}")
    fun boundTo(name: String, source: String, other: String) = assertEquals(tagOf(source, other), tagOf(source, name))

    /** [told]: "<site's tag>: <name>, <works>" by "; ". */
    @Then("the tag of the site's {string} of {string} holds of the site its tags, named and counted: {string}")
    fun variants(name: String, source: String, told: String) =
        assertEquals(
            told.split("; ").associate { v -> v.split(": ", ", ").let { (t, n, w) -> t to (n to w.toInt()) } },
            info(source, name).variants.associate { it.tag to (it.name to it.works) },
        )

    @Then("the tags found by {string} include the tag of the site's {string} of {string}")
    fun foundByName(query: String, name: String, source: String) =
        assertTrue(tags.listTags(query, null, null, null, 0, PAGE).body!!.tags.any { it.key == tagOf(source, name) })

    /** [counts]: "<site's tag>: <works>" by ", " — a work of both counted in both, once in the tag. */
    @Then("the tag of the site's {string} of {string} counts {int} works, of its site's tags {string}")
    fun mergedCounts(name: String, source: String, works: Int, counts: String) {
        val tag = info(source, name)
        assertEquals(
            works to counts.split(", ").associate { c -> c.split(": ").let { (t, n) -> t to n.toInt() } },
            tag.works to tag.variants.associate { it.tag to it.works },
        )
    }

    /** Its name, what gave it, and the sites' names in the order the name is chosen by: the liked work's first. */
    @Then("the tag of the site's {string} of {string} is named {string} by {string}, its names {string}")
    fun named(name: String, source: String, shown: String, rule: String, names: String) {
        val tag = info(source, name)
        assertEquals(Triple(shown, TagNameRule.valueOf(rule), names.split(", ")), Triple(tag.name, tag.rule, tag.names))
    }

    @Then("the tag of the site's {string} of {string} is named by {string}")
    fun namedBy(name: String, source: String, rule: String) =
        assertEquals(TagNameRule.valueOf(rule), info(source, name).rule)

    @When("the user names the tag of the site's {string} of {string} {string}")
    fun names(name: String, source: String, shown: String) {
        tags.nameTag(TagNameRequest(tagOf(source, name), shown))
    }

    @When("the user takes back the name of the tag of the site's {string} of {string}")
    fun unnames(name: String, source: String) {
        tags.nameTag(TagNameRequest(tagOf(source, name)))
    }

    @Then("the work {string} of {string} shows the tag of its {string} named {string}")
    fun shownNamed(work: String, source: String, name: String, shown: String) {
        val values = items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }
        assertEquals(shown, values.propertyValues.single { it.key == tagOf(source, name) }.name)
    }

    /** Found by the name of a site's tag of it, not its own; once, by its own name; the rest by meaning. */
    @Then("the tags of {string} found by {string} begin with the tag of its {string} named {string}, it once")
    fun foundOnce(source: String, piece: String, name: String, shown: String) {
        val found = search.listFacetValues(source, TAGS, piece, FOUND).body!!
        assertEquals(tagOf(source, name) to shown, found.first().let { it.key to it.name })
        assertEquals(1, found.count { it.key == tagOf(source, name) })
    }

    /** The site's tag taken out of the tag it is bound to, to a new tag of its own. */
    @When("the user takes the site's tag {string} of {string} out of its tag to a new one")
    fun takenOut(name: String, source: String) {
        val before = tagOf(source, name)
        val out = tags.bindSiteTag(TagBindingRequest(source, name)).body!!
        assertTrue(out.key != before, "a new tag ${out.key}")
    }

    /** The site's tag bound to another tag, the one it leaves remembered. */
    @When("the user binds the site's tag {string} of {string} to the tag of its {string}")
    fun rebound(name: String, source: String, other: String) {
        left[source to name] = tagOf(source, name)
        tags.bindSiteTag(TagBindingRequest(source, name, tagOf(source, other)))
    }

    @Then("the tags of the site {string} include the tag of its {string}, not the one its {string} left")
    fun ofSite(source: String, name: String, moved: String) {
        val ofSite = tags.listTags(null, listOf(source), null, null, 0, PAGE).body!!.tags.map { it.key }
        assertTrue(tagOf(source, name) in ofSite && left.getValue(source to moved) !in ofSite, "$ofSite")
    }

    /** Of a tag whose every site's tag is of no work now: the site's name of it, never its id. */
    @Then("the tag of the site's {string} of {string} is shown named {string}")
    fun shown(name: String, source: String, shown: String) {
        val tag = tagOf(source, name)
        assertEquals(shown, stores.typeOf(source).tags.stats.shown(Which.of(listOf(tag)))[tag])
    }

    /** A tag of that name made, the answer telling it, the work showing it, its name the user's. */
    @When("the user makes up on the work {string} of {string} the tag {string}")
    fun makesUp(work: String, source: String, name: String) {
        val made = corrections.correctFacet(source, idOf(source, work), FacetCorrection(TAGS, true, name = name)).body!!
        assertEquals(name, made.name)
        val shown = items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }
        assertEquals(made.key, shown.propertyValues.single { it.name == name }.key)
        val id = TagRepository.idOf(made.key)
        assertEquals(name, stores.typeOf(source).tags.stats.explicitNames(Which.of(listOfNotNull(id)))[id])
        madeUp = made.key
    }

    /** The same name in another case: the same tag, the work said to have it. */
    @When("the user makes up on the work {string} of {string} the tag {string} again")
    fun madeUpAgain(work: String, source: String, name: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(TAGS, true, name = name))
        val said = stores.source(source)!!.corrections.facetsOf(idOf(source, work)).filter { it.facet == TAGS }
        assertTrue(said.any { it.key == madeUp && it.added }, "$said")
    }

    @Then("the tag of the site's {string} of {string} keeps {int} work(s) out once it keeps them out")
    fun keepsOut(name: String, source: String, works: Int) {
        assertEquals(works, tags.keptOutWorks(tagOf(source, name)).body!!.works)
        assertTrue(tags.keepOutTag(TagKeptOutRequest(tagOf(source, name), true)).body!!.keepsOut)
    }

    @When("the user lets the works of the tag of the site's {string} of {string} in")
    fun letsIn(name: String, source: String) {
        tags.keepOutTag(TagKeptOutRequest(tagOf(source, name), false))
    }

    @Then("the site {string} keeps no work {string}")
    fun none(source: String, work: String) = assertNull(stores.source(source)!!.items.idOf(work))

    private companion object {
        const val TAGS = "tags"

        /** The tags of a page: every tag of the one application of the tests. */
        const val PAGE = 1000

        /** The values found to add. */
        const val FOUND = 10
    }
}
