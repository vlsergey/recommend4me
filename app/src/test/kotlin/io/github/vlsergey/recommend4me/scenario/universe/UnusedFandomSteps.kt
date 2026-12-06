package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseName
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.UnusedFandoms
import io.github.vlsergey.recommend4me.universe.withUniverses
import io.github.vlsergey.recommend4me.wholly
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * A site's fandom no work of its site has any more let go by the queue — with its universe when the two are one to one,
 * alone when the universe has a fandom of the same site of the same name that works have; one of a universe with
 * another fandom stays, and so does one of a universe the user said anything of —; one works have and no universe,
 * bound, by the queue or by the user at once.
 */
class UnusedFandomSteps(
    private val stores: Stores,
    private val universes: UniversesController,
    private val unused: UnusedFandoms,
) {
    private val sites
        get() = stores.withUniverses().first().universes.fandoms.sites

    private fun universeOf(source: String, key: String): Long =
        assertNotNull(sites.fandomOf(SiteFandomRef(source, key)), "the universe of $source's fandom $key")

    @When("the user binds the site's fandom {string} of {string} to the universe of its {string}")
    fun bound(key: String, source: String, other: String) {
        universes.bindSiteFandom(SiteFandomBinding(source, key, universeOf(source, other).toString()))
    }

    @Then("binding the site's fandom {string} of {string} to the universe of its {string} is refused")
    fun bindingRefused(key: String, source: String, other: String) {
        val binding = SiteFandomBinding(source, key, universeOf(source, other).toString())
        assertFailsWith<Refused> { universes.bindSiteFandom(binding) }
    }

    @Given("the user names the universe of the site's fandom {string} of {string} {string}")
    fun named(key: String, source: String, name: String) {
        universes.nameUniverse(UniverseName(universeOf(source, key).toString(), name))
    }

    /** As a migration of a source's file keying the works anew leaves it: the works have it, no universe does. */
    @Given("the site's fandom {string} of {string} is left of no universe")
    fun unbound(key: String, source: String) {
        sites.unbind(SiteFandomRef(source, key))
        assertNull(sites.fandomOf(SiteFandomRef(source, key)))
    }

    @When("the queue lets go of the sites' fandoms no work has")
    fun letGo() {
        wholly { unused.letGo(it) }
    }

    @Then("the site's fandom {string} of {string} is of no universe")
    fun ofNone(key: String, source: String) = assertNull(sites.fandomOf(SiteFandomRef(source, key)))

    @Then("the site's fandom {string} of {string} is of a universe")
    fun ofOne(key: String, source: String) {
        universeOf(source, key)
    }
}
