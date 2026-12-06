package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.SiteTagRef
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagVectors
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tag.TagsController
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.time.Instant
import kotlin.test.assertEquals

/**
 * The tags of two sites: two till the user merges them, the user's answers on either moving to the one kept, in each
 * site's database — on the start, of a merge a stop left unmoved —; a tag named and counted of its works, a work of
 * several items once; one named by the text itself on another site found before the tags of this site that hold it.
 */
class TagMergeSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val tagService: Tags,
    private val renaming: TagRenaming,
    private val corrections: CorrectionsController,
    private val search: SearchController,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val tagVectors: TagVectors,
) {
    /** The key of the tag merged away last. */
    private var mergedAway: String? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    /** The user's words on the tags of the work, by the tags' keys: yes or no of each. */
    private fun words(source: String, work: String) =
        stores
            .source(source)!!
            .corrections
            .facetsOf(idOf(source, work))
            .filter { it.facet == TAGS }
            .map {
                it.key to it.added
            }

    /**
     * What the background makes of the works and the tags written now: the documents of the list and their texts'
     * vectors, the tags named and counted ([TagRenaming.rename]), their vectors — the screen of the tags reads them.
     */
    @When("the tags of {string} are counted and their vectors made, as the background does")
    fun refreshed(source: String) = inBackground {
        val type = stores.source(source)!!.type
        indexing.writeWaiting(type)
        textVectors.encodeNow(type)
        tagService.scope()?.let { renaming.rename(it, it.facet) }
        tagVectors.fill()
    }

    @When("the tags are named and counted, as after the quiet")
    fun counted() = inBackground { tagService.scope()?.let { renaming.rename(it, it.facet) } }

    @Then("the tags of {string} found by {string} are the tag of the site's {string} of {string} alone")
    fun found(source: String, piece: String, name: String, of: String) =
        assertEquals(listOf(tagOf(of, name)), search.listFacetValues(source, TAGS, piece, 1).body!!.map { it.key })

    @When("the user says the work {string} of {string} has the tag of the site's {string} of {string}")
    fun has(work: String, source: String, name: String, of: String) {
        corrections.correctFacet(source, idOf(source, work), FacetCorrection(TAGS, added = true, key = tagOf(of, name)))
    }

    @When("the user says the work {string} of {string} has not the tag of the site's {string} of {string}")
    fun hasNot(work: String, source: String, name: String, of: String) {
        corrections.correctFacet(
            source,
            idOf(source, work),
            FacetCorrection(TAGS, added = false, key = tagOf(of, name)),
        )
    }

    /** The two tags one, the first kept: the second's key gone. */
    @When("the user merges the tag of the site's {string} of {string} into that of its {string} of {string}")
    fun merged(away: String, awaySource: String, kept: String, keptSource: String) {
        mergedAway = tagOf(awaySource, away)
        tags.relateTags(TagRelationRequest(tagOf(keptSource, kept), mergedAway!!, TagRelation.MERGED))
    }

    /** The tags merged in the database, the application stopped before the user's answers moved. */
    @When(
        "the tag of the site's {string} of {string} is merged into that of its {string} of {string}, the " +
            "application stopping before the answers moved"
    )
    fun stopped(away: String, awaySource: String, kept: String, keptSource: String) {
        mergedAway = tagOf(awaySource, away)
        val relations = stores.typeOf(keptSource).tags.relations
        relations.merge(
            TagRepository.idOf(mergedAway!!)!!,
            TagRepository.idOf(tagOf(keptSource, kept))!!,
            Instant.now(),
        )
    }

    @When("the tags start again") fun started() = renaming.start()

    @Then("no merge of the tags of {string} waits")
    fun noneWaits(type: String) = assertEquals(emptyList(), stores.type(type)!!.tags.relations.pendingMerges())

    @Then("the tag merged away is no more")
    fun gone() = assertNotFound(Refusal.NO_SUCH_TAG) { tags.getTag(mergedAway!!) }

    @Then("the tag of the site's {string} of {string} holds the site's tags {string}")
    fun holds(name: String, source: String, refs: String) =
        assertEquals(
            refs.split(", ").map { it.split(':').let { (site, tag) -> SiteTagRef(site, tag) } }.toSet(),
            tags.getTag(tagOf(source, name)).body!!.variants.map { SiteTagRef(it.source, it.tag) }.toSet(),
        )

    @Then(
        "the user's one word on the tags of the work {string} of {string} is that it has the tag of its {string} " +
            "of {string}"
    )
    fun word(work: String, source: String, name: String, of: String) =
        assertEquals(listOf(tagOf(of, name) to true), words(source, work))

    @Then(
        "the user's one word on the tags of the work {string} of {string} is that it has not the tag of its " +
            "{string} of {string}"
    )
    fun wordNot(work: String, source: String, name: String, of: String) =
        assertEquals(listOf(tagOf(of, name) to false), words(source, work))

    @Then("the user's one word on the tags of the work {string} of {string} is that it has the tag merged away")
    fun stale(work: String, source: String) = assertEquals(listOf(mergedAway to true), words(source, work))

    @Then("the tag of the site's {string} of {string} counts {int} work(s), {int} graded, {int} liked")
    fun counts(name: String, source: String, works: Int, graded: Int, liked: Int) {
        val tag = tags.getTag(tagOf(source, name)).body!!
        assertEquals(Triple(works, graded, liked), Triple(tag.works, tag.graded, tag.liked))
    }

    @Then(
        "the tag of the site's {string} of {string} counts of the site {string} {int} work(s), {int} graded, " +
            "{int} liked"
    )
    fun countsOf(name: String, source: String, of: String, works: Int, graded: Int, liked: Int) {
        val variant = tags.getTag(tagOf(source, name)).body!!.variants.single { it.source == of }
        assertEquals(Triple(works, graded, liked), Triple(variant.works, variant.graded, variant.liked))
    }

    private companion object {
        const val TAGS = "tags"
    }
}
