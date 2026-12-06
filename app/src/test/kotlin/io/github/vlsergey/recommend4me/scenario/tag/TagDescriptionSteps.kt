package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.WantedPageInfo
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals

/**
 * A site's tags described by the site: one not described yet asked of the browser — the one queue of the pages the
 * application wants of the site — as a page of the site sent hands the browser the oldest few requests of its site, and
 * described by what the site answers.
 */
class TagDescriptionSteps(
    private val captures: CaptureController,
    private val tags: TagsController,
    private val stores: Stores,
    private val background: HeldBackground,
) {
    /** What the browser was asked for with the answer of the last page sent. */
    private var wanted: List<WantedPageInfo> = emptyList()

    private fun describe(source: String, tag: String) = "https://$source.example/tags/$tag"

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.type("books")!!.tags.bindingsOf(source, listOf(name)).getValue(name))

    @When("the extension sends the page of the work {string} of {string} of the tags {string}")
    fun sent(work: String, source: String, names: String) {
        val body = "$work|A tale of $work|$names|A tale of $work|"
        wanted =
            captures.capturePage(CaptureRequest("https://$source.example/work/$work", body)).body!!.wanted.orEmpty()
        background.run()
    }

    @Then("the tag {string} of {string} awaits the description of {string}")
    fun awaits(name: String, source: String, origin: String) =
        assertEquals(listOf(origin), tags.getTag(tagOf(source, name)).body!!.awaitedDescriptions)

    @Then("the tag {string} of {string} awaits no description")
    fun awaitsNone(name: String, source: String) =
        assertEquals(emptyList(), tags.getTag(tagOf(source, name)).body!!.awaitedDescriptions)

    /** The descriptions of the site's tags [names] the browser was asked for, of them, in the order asked. */
    @Then(
        "the browser was asked the descriptions of the tags {string} of {string} in this order, the first by its form"
    )
    fun asked(names: String, source: String) {
        val own = names.split(", ").map { describe(source, it) }
        val asked = wanted.filter { it.url in own }
        assertEquals(own, asked.map { it.url })
        assertEquals(mapOf("tag" to names.substringBefore(", ")), asked.first().form)
    }

    @Then("the browser was asked no description of the tags {string} of {string}")
    fun askedNone(names: String, source: String) {
        val own = names.split(", ").map { describe(source, it) }
        assertEquals(emptyList(), wanted.filter { it.url in own })
    }

    @When("the site answers the description of its tag {string} of {string} with {string}")
    fun answered(name: String, source: String, text: String) {
        captures.capturePage(CaptureRequest(describe(source, name), text))
    }

    @Then("the tag {string} of {string} is described by its site as {string}")
    fun described(name: String, source: String, text: String) =
        assertEquals(
            listOf(text),
            tags.getTag(tagOf(source, name)).body!!.descriptions.filter { it.origin == source }.map { it.text },
        )

    companion object {
        /** The site of the scenario: a capture hands the browser the oldest requests of its site, its own alone. */
        const val SITE = "descsite"
    }
}
