package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.tag.TagRepository
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The work's tags worked out of the site's, as its page and its screen show them: of an untagged work the likeliest of
 * its kind, the likeliest others offered beside, more asked for the likeliest first; the site's tags its word, shown as
 * they are — the mistaken one the least likely, never hidden — and marked as the site's before the model's own offers;
 * a tag answered on shown so, one taken away crossed out with its chance. How far a chance reaches is the model's of
 * the works of the type, of the other scenarios' too, in the one application of the tests.
 */
class TagOfferSteps(
    private val stores: Stores,
    private val pages: PagesController,
    private val items: ItemsController,
    private val suggestions: SuggestionsController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized tag the site's tag [name] is bound to. */
    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    private fun tagsOf(source: String, names: String) = names.split(", ").map { tagOf(source, it) }

    /** The work's tags as the site's page shows them. */
    private fun onPage(source: String, work: String) =
        pages
            .getPage("https://$source.example/work/$work")
            .body!!
            .item!!
            .facets
            .single { it.facet == TAGS }
            .propertyValues

    /** The work's tags as its screen shows them. */
    private fun onScreen(source: String, work: String) =
        items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }

    @Then(
        "of the work {string} of {string} the likeliest tag unanswered is one of its {string}, its {string} but offered"
    )
    fun ofItsKind(work: String, source: String, kind: String, other: String) {
        val given = onPage(source, work)
        val likeliest = given.filter { it.corrected == null }.maxByOrNull { it.chance ?: 0.0 }
        assertTrue(likeliest?.key in tagsOf(source, kind), "given $given")
        assertTrue(given.none { it.key == tagOf(source, other) && it.offered != true }, "given $given")
    }

    /** Beside what it is given, the likeliest others offered: some the site does not give. */
    @Then("the work {string} of {string} is given or offered {int} tags at least")
    fun offered(work: String, source: String, least: Int) {
        val given = onPage(source, work)
        assertTrue(given.count { it.corrected == null } >= least, "given $given")
    }

    /**
     * Asked for more: every other value, the likeliest first — the offered among them, those of no chance kept after.
     */
    @Then("the more tags of the work {string} of {string} hold every one offered and more, the likeliest first")
    fun more(work: String, source: String) {
        val given = onPage(source, work)
        val more = suggestions.getCandidates(source, idOf(source, work), TAGS, null, null).body!!
        val offered = given.filter { it.offered == true }.map { it.key }.toSet()
        assertTrue(more.map { it.key }.containsAll(offered) && more.size > offered.size, "more $more, $offered")
        assertTrue(more.none { c -> given.any { it.key == c.key && it.offered != true } }, "none given: $more")
        assertTrue(more.zipWithNext().all { (a, b) -> a.chance!! >= b.chance!! }, "the likeliest first: $more")
    }

    @Then("the values suggested for the work {string} of {string} are of the site's fields, each named, of a chance")
    fun suggested(work: String, source: String) {
        val suggested = suggestions.getSuggestions(source, idOf(source, work)).body!!
        val facets = stores.source(source)!!.schema.facets.map { it.key }.toSet()
        assertTrue(suggested.all { it.facet in facets }, "suggested $suggested")
        assertTrue(
            suggested.flatMap { it.suggested }.all { it.name.isNotEmpty() && it.chance in 0.0..1.0 },
            "$suggested",
        )
    }

    /** The site's word: its own field, shown as it is, not to answer on; the tags the work's field to answer on. */
    @Then("the site's tags of the work {string} of {string} are {string}, not to answer on")
    fun siteTags(work: String, source: String, keys: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        val tag = facets.single { it.facet == "tag" }
        assertEquals(keys.split(", ").toSet() to false, tag.propertyValues.map { it.key }.toSet() to tag.editable)
        assertEquals(true, facets.single { it.facet == TAGS }.editable)
    }

    /**
     * Of its kind's tags the one the user gives every work of the kind likely; the site's mistaken one less than both.
     */
    @Then("the work {string} of {string} likely has its tag {string}, its {string} less likely than it and {string}")
    fun likely(work: String, source: String, own: String, mistaken: String, other: String) {
        val worked = onScreen(source, work).propertyValues
        fun chanceOf(name: String) = worked.find { it.key == tagOf(source, name) }?.chance ?: 0.0
        assertTrue(chanceOf(own) > EVEN, "the work's tags $worked")
        assertTrue(chanceOf(mistaken) < chanceOf(own) && chanceOf(mistaken) < chanceOf(other), "$mistaken: $worked")
    }

    /** The site's tag shown all the same, unlikely as it is — never hidden —, by its name, with its chance. */
    @Then("the work {string} of {string} shows its tag {string} by its name, with its chance")
    fun shown(work: String, source: String, name: String) {
        val tag = assertNotNull(onScreen(source, work).propertyValues.find { it.key == tagOf(source, name) })
        assertEquals(name, tag.name.lowercase())
        assertNotNull(tag.chance, "the chance of $name: $tag")
    }

    /** Marked as the site's, told apart from the model's offers; the model's own after every one of the site's. */
    @Then("the work {string} of {string} shows its tags {string} as the site's, the model's offers after them")
    fun marked(work: String, source: String, names: String) {
        val worked = onScreen(source, work).propertyValues
        val site = tagsOf(source, names).toSet()
        assertTrue(site.all { k -> worked.single { it.key == k }.fromSite == true }, "$worked")
        assertTrue(worked.none { it.fromSite == true && it.key !in site }, "$worked")
        val siteAt = worked.indexOfLast { it.fromSite == true }
        assertTrue(
            worked.withIndex().none { (i, v) -> v.offered == true && v.fromSite != true && i < siteAt },
            "$worked",
        )
    }

    /**
     * Confirmed where the model gave it, added where it only offered it; a value taken away still shown, crossed out,
     * with the model's chance to keep its place by.
     */
    @Then(
        "the page of the work {string} of {string} shows its tag {string} said, its {string} taken away with its chance"
    )
    fun answered(work: String, source: String, said: String, away: String) {
        val tags = onPage(source, work)
        val yes = tags.single { it.key == tagOf(source, said) }.corrected
        assertTrue(yes in setOf(FacetValueInfo.Corrected.CONFIRMED, FacetValueInfo.Corrected.ADDED), "$said: $yes")
        val no = tags.single { it.key == tagOf(source, away) }
        assertEquals(FacetValueInfo.Corrected.REMOVED, no.corrected, "$away taken away: $tags")
        assertTrue(no.chance != null, "$away keeps its chance: $no")
    }

    @Then("the page of the work {string} of {string} shows its tag named {string}")
    fun named(work: String, source: String, name: String) =
        assertTrue(onPage(source, work).any { it.name == name }, "${onPage(source, work)}")

    private companion object {
        const val TAGS = "tags"
        const val EVEN = 0.5
    }
}
