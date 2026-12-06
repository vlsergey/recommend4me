package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomDictionary
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.wholly
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What a site says of its fandoms between them, of a fandom's own page: its synonyms and the fandoms above it — done on
 * the universes at once; and the user's word on them, a page read again undoing none of it.
 */
class FandomWordSteps(
    private val captures: CaptureController,
    private val universes: UniversesController,
    private val stores: Stores,
) {
    /** The universes the site's fandoms were of when the scenario noted them, by the site's fandoms. */
    private val noted = HashMap<String, Long>()

    private val fandoms
        get() = stores.type("books")!!.universes.fandoms

    private fun universeOf(source: String, key: String): Long =
        assertNotNull(fandoms.sites.fandomOf(SiteFandomRef(source, key)), "the universe of $source's fandom $key")

    private fun parentsOf(universe: Long) = wholly { FandomDictionary.load(it, fandoms) }.parentsOf(universe)

    private fun listed(keys: String) = keys.split(", ").filter { it.isNotEmpty() }.joinToString(",")

    @When("the site {string} sends the page of its fandom {string}: its synonyms {string}, above it {string}")
    fun fandomPage(source: String, key: String, synonyms: String, parents: String) {
        captures.capturePage(
            CaptureRequest("https://$source.example/words/fandom/$key", "${listed(synonyms)}|${listed(parents)}|")
        )
    }

    /** The universes of the site's two fandoms noted: two. */
    @Then("the site's fandoms {string} and {string} of {string} are of two universes, noted")
    fun two(one: String, other: String, source: String) {
        noted[one] = universeOf(source, one)
        noted[other] = universeOf(source, other)
        assertNotEquals(noted[one], noted[other])
    }

    @Then("the universe of the site's fandom {string} of {string} is noted")
    fun note(key: String, source: String) {
        noted[key] = universeOf(source, key)
    }

    @Then("the site's fandom {string} of {string} is of the universe of its {string}")
    fun same(key: String, source: String, other: String) =
        assertEquals(universeOf(source, other), universeOf(source, key))

    /** The universe noted of the site's fandom [key] gone: merged into another. */
    @Then("the universe noted of the site's fandom {string} is gone")
    fun gone(key: String) = assertFalse(fandoms.exists(noted.getValue(key)))

    @Then("the universe of the site's fandom {string} of {string} is under the universe of its {string} alone")
    fun under(key: String, source: String, parent: String) =
        assertEquals(setOf(universeOf(source, parent)), parentsOf(universeOf(source, key)))

    @Then("the universe of the site's fandom {string} of {string} is under no universe")
    fun underNone(key: String, source: String) = assertTrue(parentsOf(universeOf(source, key)).isEmpty())

    /** The site's fandom taken out of the universe it is of, a universe of its own made of it, noted. */
    @When("the user takes the site's fandom {string} of {string} out of its universe")
    fun takenOut(key: String, source: String) {
        val before = universeOf(source, key)
        universes.bindSiteFandom(SiteFandomBinding(source, key))
        noted[key] = universeOf(source, key)
        assertNotEquals(before, noted[key])
    }

    @When(
        "the user takes the universe of the site's fandom {string} of {string} from under the universe of its {string}"
    )
    fun fromUnder(key: String, source: String, parent: String) {
        val request =
            UniverseRelationRequest(
                universeOf(source, parent).toString(),
                universeOf(source, key).toString(),
                UniverseRelation.NONE,
            )
        universes.relateUniverses(request)
    }

    @Then("the site's fandom {string} of {string} is of the universe noted of it")
    fun stays(key: String, source: String) = assertEquals(noted.getValue(key), universeOf(source, key))
}
