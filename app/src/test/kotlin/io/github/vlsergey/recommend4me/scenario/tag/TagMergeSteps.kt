package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.source.Stores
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
 * The tags merged, of two sites as of one, and what the background makes of the tags after the quiet: named and
 * counted, their vectors made; a merge a stop left with the user's answers unmoved, finished on the start.
 */
class TagMergeSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val tagService: Tags,
    private val renaming: TagRenaming,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val tagVectors: TagVectors,
) {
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

    /** The two tags one, the first merged into the second. */
    @When("the user merges the tag of the site's {string} of {string} into that of its {string} of {string}")
    fun merged(away: String, awaySource: String, kept: String, keptSource: String) {
        val request =
            TagRelationRequest(stores.tagOf(keptSource, kept), stores.tagOf(awaySource, away), TagRelation.MERGED)
        tags.relateTags(request)
    }

    /** The tags merged in the database, the application stopped before the user's answers moved. */
    @When(
        "the tag of the site's {string} of {string} is merged into that of its {string} of {string}, the " +
            "application stopping before the answers moved"
    )
    fun stopped(away: String, awaySource: String, kept: String, keptSource: String) {
        val relations = stores.typeOf(keptSource).tags.relations
        relations.merge(
            TagRepository.idOf(stores.tagOf(awaySource, away))!!,
            TagRepository.idOf(stores.tagOf(keptSource, kept))!!,
            Instant.now(),
        )
    }

    @When("the tags start again") fun started() = renaming.start()

    @Then("no merge of the tags of {string} waits")
    fun noneWaits(type: String) = assertEquals(emptyList(), stores.type(type)!!.tags.relations.pendingMerges())
}
