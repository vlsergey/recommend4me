package io.github.vlsergey.recommend4me.scenario.suggestion

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.contenttype.TypesController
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
 * the works of the site's own type ([TYPE]).
 */
class TagOfferSteps(
    private val stores: Stores,
    private val pages: PagesController,
    private val items: ItemsController,
    private val suggestions: SuggestionsController,
    private val types: TypesController,
) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The normalized tag the site's tag [name] is bound to; of a name no site's tag has, the name itself. */
    private fun tagOf(source: String, name: String) =
        stores.typeOf(source).tags.bindingsOf(source, listOf(name))[name]?.let { TagRepository.key(it) } ?: name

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
        items.getItem(source, idOf(source, work)).body!!.allFacets.single { it.facet == TAGS }.propertyValues

    /**
     * What the work's page or screen ("on its") shows of its tags, a row a claim: of a tag by its name — "said", "taken
     * away, with its chance", "by its name", "by its name, with its chance", "likely", "less likely than <a> and <b>",
     * "offered, if at all" —; of "the likeliest unanswered", "one of <names>"; of "given or offered", "<n> at least" or
     * "<n> at least of each group, or every one of it"; of "more, asked for", "every one offered and more, the
     * likeliest first"; of "more of a group, asked for", "<group>: of that group alone, the likeliest first"; of
     * "suggested", "of the site's fields, each named, of a chance"; of "the site's own", "<names>, not to answer on";
     * of several tags by their names, "the site's, the model's offers after them".
     */
    @Then("the tags of the work {string} of {string} show:")
    fun show(work: String, source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val tags = row["tags"].orEmpty()
            val claim = row["as"].orEmpty()
            val shown = if (row["on its"] == "page") onPage(source, work) else onScreen(source, work)
            when (tags) {
                "the likeliest unanswered" -> likeliest(source, shown, claim)
                "given or offered" ->
                    if (claim.endsWith(OF_EACH_GROUP)) ofEachGroup(source, work, shown, least(claim))
                    else assertTrue(shown.count { it.corrected == null } >= least(claim), "$shown")
                "more, asked for" -> more(source, work, shown)
                "more of a group, asked for" -> moreOfGroup(source, work, claim)
                "suggested" -> suggested(source, work)
                "the site's own" -> siteOwn(source, work, claim)
                else -> if (", " in tags) site(source, shown, tags) else one(source, shown, tags, claim)
            }
        }

    private fun least(claim: String) = claim.substringBefore(" at least").toInt()

    /**
     * Of every group of the work's tags shown or to be asked for, so many at least given or offered unanswered
     * ([least]) — every one of the group, when it has fewer.
     */
    private fun ofEachGroup(source: String, work: String, shown: List<FacetValueInfo>, least: Int) {
        val open = shown.filter { it.corrected == null }
        val keys = open.map { it.key }.toSet()
        val every = suggestions.getCandidates(source, idOf(source, work), TAGS, null, null, null).body!!
        (open.map { it.group } + every.map { it.group }).toSet().forEach { group ->
            val here = open.count { it.group == group }
            val more = every.count { it.group == group && it.key !in keys }
            assertTrue(here >= minOf(least, here + more), "$group: $here shown, $more more of $shown")
        }
    }

    /**
     * "…" of a group ("<group>: of that group alone, the likeliest first"): every candidate of the group and none of
     * another, as of every one asked for, the likeliest first.
     */
    private fun moreOfGroup(source: String, work: String, claim: String) {
        val group = TagGroupKey.forValue(claim.substringBefore(":"))
        val id = idOf(source, work)
        val every = suggestions.getCandidates(source, id, TAGS, null, null, null).body!!
        val more = suggestions.getCandidates(source, id, TAGS, null, null, group).body!!
        assertTrue(more.isNotEmpty(), "none of $group of $every")
        assertEquals(every.filter { it.group == group }.map { it.key }, more.map { it.key }, "$group of $every")
        assertTrue(more.zipWithNext().all { (a, b) -> a.chance!! >= b.chance!! }, "the likeliest first: $more")
    }

    private fun likeliest(source: String, shown: List<FacetValueInfo>, claim: String) {
        val likeliest =
            shown
                .filter { it.corrected == null }
                .maxWithOrNull(Comparator.comparingDouble<FacetValueInfo> { it.chance ?: 0.0 })
        assertTrue(likeliest?.key in tagsOf(source, claim.removePrefix("one of ")), "the likeliest of $shown")
    }

    /**
     * Asked for more: every other value, the likeliest first — the offered among them, those of no chance kept after.
     */
    private fun more(source: String, work: String, given: List<FacetValueInfo>) {
        val more = suggestions.getCandidates(source, idOf(source, work), TAGS, null, null, null).body!!
        val offered = given.filter { it.offered == true }.map { it.key }.toSet()
        assertTrue(more.map { it.key }.containsAll(offered) && more.size > offered.size, "more $more, $offered")
        assertTrue(more.none { c -> given.any { it.key == c.key && it.offered != true } }, "none given: $more")
        assertTrue(more.zipWithNext().all { (a, b) -> a.chance!! >= b.chance!! }, "the likeliest first: $more")
    }

    private fun suggested(source: String, work: String) {
        val suggested = suggestions.getSuggestions(source, idOf(source, work)).body!!
        val facets = types.listTypes().body!!.flatMap { it.sources }.single { it.id == source }.facets.map { it.key }
        assertTrue(suggested.all { it.facet in facets }, "suggested $suggested of $facets")
        assertTrue(
            suggested.flatMap { it.suggested }.all { it.name.isNotEmpty() && it.chance in 0.0..1.0 },
            "$suggested",
        )
    }

    /** The site's word: its own field, shown as it is, not to answer on; the tags the work's field to answer on. */
    private fun siteOwn(source: String, work: String, claim: String) {
        val facets = items.getItem(source, idOf(source, work)).body!!.allFacets
        val tag = facets.single { it.facet == "tag" }
        val keys = claim.removeSuffix(", not to answer on").split(", ").toSet()
        assertEquals(keys to false, tag.propertyValues.map { it.key }.toSet() to tag.editable)
        assertEquals(true, facets.single { it.facet == TAGS }.editable)
    }

    /** Marked as the site's, told apart from the model's offers; the model's own after every one of the site's. */
    private fun site(source: String, worked: List<FacetValueInfo>, names: String) {
        val site = tagsOf(source, names).toSet()
        assertTrue(site.all { k -> worked.single { it.key == k }.fromSite == true }, "$worked")
        assertTrue(worked.none { it.fromSite == true && it.key !in site }, "$worked")
        val siteAt = worked.indexOfLast { it.fromSite == true }
        assertTrue(
            worked.withIndex().none { (i, v) -> v.offered == true && v.fromSite != true && i < siteAt },
            "$worked",
        )
    }

    private fun one(source: String, shown: List<FacetValueInfo>, name: String, claim: String) {
        val key = tagOf(source, name)
        val tag = shown.find { it.key == key } ?: shown.find { it.name == name }
        fun chanceOf(other: String) = shown.find { it.key == tagOf(source, other) }?.chance ?: 0.0
        when {
            claim == "offered, if at all" -> assertTrue(tag == null || tag.offered == true, "$tag")
            claim == "said" ->
                assertTrue(tag?.corrected in setOf(FacetValueInfo.Corrected.CONFIRMED, FacetValueInfo.Corrected.ADDED))
            claim == "taken away, with its chance" -> {
                assertEquals(FacetValueInfo.Corrected.REMOVED, tag?.corrected, "$name taken away: $shown")
                assertTrue(tag!!.chance != null, "$name keeps its chance: $tag")
            }
            claim == "by its name" -> assertNotNull(tag, "$name among $shown")
            claim == "by its name, with its chance" -> {
                assertEquals(name, assertNotNull(tag, "$name among $shown").name.lowercase())
                assertNotNull(tag.chance, "the chance of $name: $tag")
            }
            claim == "likely" -> assertTrue(chanceOf(name) > EVEN, "$name of $shown")
            claim.startsWith(LESS) -> {
                val others = claim.removePrefix(LESS).split(" and ")
                assertTrue(others.all { chanceOf(name) < chanceOf(it) }, "$name less than $others: $shown")
            }
            else -> error("no claim \"$claim\" of a tag")
        }
    }

    companion object {
        /**
         * The site of the scenarios of the tags worked out of the site's (`site-pages-and-tags.feature`), its models of
         * its own works alone.
         */
        const val SITE = "tagsite"

        /**
         * Its content type, a kind of books of its own: the values its fields are learnt over are the ones its own
         * scenarios made, not the tags every other scenario added to the books (CI of 990ee6d8: of 38 works, 773 tags
         * of the books, the likeliest of a work a toss of the processor's digits).
         */
        const val TYPE = "tagbooks"

        private const val TAGS = "tags"
        private const val OF_EACH_GROUP = " of each group, or every one of it"
        private const val EVEN = 0.5
        private const val LESS = "less likely than "
    }
}
