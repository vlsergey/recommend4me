package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.capture.CaptureController

/**
 * What a site says of its tags between them, of a tag's own page: its synonyms, the tags right above and under it —
 * done in the queue on the normalized tags.
 */
class TagWordSteps(private val captures: CaptureController) {
    private fun listed(names: String) = names.split(", ").filter { it.isNotEmpty() }.joinToString(",")

    @When(
        "the site {string} sends the page of its tag {string}: its synonyms {string}, above it {string}, " +
            "under it {string}"
    )
    fun tagPage(source: String, key: String, synonyms: String, parents: String, children: String) {
        val page = listOf(synonyms, parents, children).joinToString("|") { listed(it) }
        captures.capturePage(CaptureRequest("https://$source.example/words/tag/$key", page))
    }
}
