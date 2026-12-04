package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.After
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagIgnoredRequest
import io.github.vlsergey.recommend4me.tag.TagsController

/**
 * The normalized tags as the user handles them on the screen of the tags: one ignored — it stays with its works, the
 * model reads it no more —, taken back after the scenario.
 */
class TagSteps(private val tags: TagsController) {
    /** The keys of the tags the scenario ignored: no longer ignored after it. */
    private val ignored = ArrayList<String>()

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

    @After
    fun noLongerIgnored() {
        ignored.forEach { tags.ignoreTag(TagIgnoredRequest(it, false)) }
        ignored.clear()
    }

    private companion object {
        /** The tags found by a name asked for at most: the one of the scenario among them. */
        const val LISTED = 20
    }
}
