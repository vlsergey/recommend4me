package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import java.time.Instant

/** The tags merged, of two sites as of one; a merge the application's stop left with the user's answers unmoved. */
class TagMergeSteps(private val stores: Stores, private val tags: TagsController) {
    /** The two tags one, the first merged into the second. */
    @When("the user merges the tag of the site's {string} of {string} into that of its {string} of {string}")
    fun merged(away: String, awaySource: String, kept: String, keptSource: String) {
        val request =
            TagRelationRequest(stores.tagOf(keptSource, kept), stores.tagOf(awaySource, away), TagRelation.MERGED)
        tags.relateTags(request)
    }

    /**
     * An outer failure: the application stopped in the middle of a merge, the tags merged in the database and the
     * user's answers not moved yet — written as the merge writes them, for nothing the user does stops it there.
     */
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
}
