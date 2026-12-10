package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.marking.MarkingController
import io.github.vlsergey.recommend4me.page.PagesController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertTrue

/**
 * The values of a work's tags are the tags of the dictionary alone: every one its screen, its site's page and its "…"
 * show and offer is a tag the screen of the tags opens, and an answer by a key that is no tag — a word, a site's own
 * key of its tag, a number of no tag — is refused, by the field and by the marking alike.
 */
class TagKeySteps(
    private val stores: Stores,
    private val corrections: CorrectionsController,
    private val marking: MarkingController,
    private val items: ItemsController,
    private val pages: PagesController,
    private val suggestions: SuggestionsController,
    private val tags: TagsController,
) {
    /** Every answer on the tags of the work by the [key] refused as no tag: yes and no by the field, every verdict. */
    @Then("answering on the tags of the work {string} of {string} by the key {string} is refused: no such tag")
    fun refused(work: String, source: String, key: String) {
        val id = stores.workOf(source, work)
        listOf(true, false).forEach { has ->
            assertNotFound(Refusal.NO_SUCH_TAG) {
                corrections.correctFacet(source, id, FacetCorrection(TAGS, has, key = key))
            }
        }
        MarkVerdict.entries.forEach { verdict ->
            assertNotFound(Refusal.NO_SUCH_TAG) { marking.answerMarking(MarkAnswer(source, id, TAGS, key, verdict)) }
        }
    }

    /**
     * Every tag the work is shown with, offered and crossed out with on its screen and on its site's page, and every
     * one "…" offers it, is a tag the screen of the tags opens.
     */
    @Then("every tag the work {string} of {string} is shown or offered is a tag of the dictionary")
    fun ofDictionary(work: String, source: String) {
        val id = stores.workOf(source, work)
        val screen = items.getItem(source, id).body!!.allFacets.filter { it.facet == TAGS }
        val page = pages.getPage("https://$source.example/work/$work").body!!.item!!.facets.filter { it.facet == TAGS }
        val more = suggestions.getCandidates(source, id, TAGS, ALL, null).body.orEmpty().map { it.key }
        val keys = (screen + page).flatMap { f -> f.propertyValues.map { it.key } } + more
        assertTrue(keys.isNotEmpty(), "no tag of $work shown or offered")
        val none = keys.distinct().filter { key -> runCatching { tags.getTag(key) }.exceptionOrNull() is Refused }
        assertTrue(none.isEmpty(), "no tags of the dictionary: $none, of $keys")
    }

    companion object {
        /** The site of the scenarios of the tags' keys: its tags' model learnt of its own works alone. */
        const val SITE = "tagkeys"

        private const val TAGS = "tags"

        /** Every tag "…" offers: no limit of a page. */
        private const val ALL = 10000
    }
}
