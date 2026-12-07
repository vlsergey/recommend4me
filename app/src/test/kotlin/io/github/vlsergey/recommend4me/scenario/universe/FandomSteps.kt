package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.UnusedFandoms
import io.github.vlsergey.recommend4me.universe.withUniverses
import io.github.vlsergey.recommend4me.wholly
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * THE SITES' FANDOMS AND THEIR UNIVERSES: what universe each fandom of a site is of, noted by words of the scenario's
 * own; the user moving a fandom to a universe of its own, under the one it leaves, to another universe, or letting it
 * go; what a site's pages tell of its fandoms — their synonyms, the fandoms above them, what each is of; a fandom works
 * have left of no universe, as a migration of a source's file keying the works anew leaves it; the fandoms no work has
 * let go of in the background.
 */
class FandomSteps(
    private val refs: UniverseSteps,
    private val universes: UniversesController,
    private val captures: CaptureController,
    private val stores: Stores,
    private val unused: UnusedFandoms,
) {
    private val sites
        get() = stores.withUniverses().first().universes.fandoms.sites

    /**
     * The universe of every fandom of the site, a row a fandom and a word for its universe: the same word, the same
     * universe; two words of one table, two universes; a word of the scenario's noted of the universe the first time,
     * the same universe after; "none" of a fandom of no universe.
     */
    @Then("the fandoms of {string} are of the universes:")
    fun fandomsOf(source: String, rows: DataTable) {
        val seen = HashMap<String, String>()
        rows.asMaps().forEach { row ->
            val fandom = row.getValue("fandom")!!
            val word = row.getValue("universe")!!
            val value = refs.fandomUniverse(source, fandom)
            if (word == NONE) assertNull(value, "the universe of $fandom")
            else {
                assertNotNull(value, "the universe of $fandom")
                refs.note(word, value)
                assertEquals(seen.getOrPut(word) { value }, value, "$fandom of \"$word\"")
            }
        }
        assertEquals(seen.size, seen.values.toSet().size, "a universe of every word: $seen")
    }

    /**
     * The user moves every fandom of a row "to": "a universe of its own", "a universe of its own, under the one it
     * leaves", a universe named as [UniverseSteps] names it, or "nowhere" — let go, its universe staying; a row refused
     * tells the key of the refusal in the column "refused" ("refused" of any).
     */
    @When("the user moves the fandoms of {string}:")
    fun moves(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val fandom = row.getValue("fandom")!!
            val to = row.getValue("to")!!
            val refusal = row["refused"].orEmpty()
            if (refusal.isEmpty()) moved(source, fandom, to)
            else {
                val refused = assertFailsWith<Refused> { moved(source, fandom, to) }
                if (refusal != "refused") assertEquals(refusal, refused.refusal.code, "${refused.message}")
            }
        }

    private fun moved(source: String, fandom: String, to: String) {
        val was = refs.fandomUniverse(source, fandom)
        when (to) {
            "nowhere" -> {
                assertEquals(was, universes.letGoSiteFandom(source, fandom).body!!.value)
                assertNull(refs.fandomUniverse(source, fandom))
            }
            OWN -> assertNotEquals(was, universes.bindSiteFandom(SiteFandomBinding(source, fandom)).body!!.value)
            "$OWN, under the one it leaves" -> {
                universes.bindSiteFandom(SiteFandomBinding(source, fandom, under = true))
            }
            else -> {
                universes.bindSiteFandom(SiteFandomBinding(source, fandom, refs.valueOf(to)))
            }
        }
    }

    /**
     * What the site's pages tell of its fandoms, sent as the extension sends them, a row a fandom: the page of a fandom
     * its "synonyms" and the fandoms "above" it (by commas); the page saying what a fandom is of, its "description"
     * (blank, of a page saying nothing).
     */
    @When("the site {string} tells of its fandoms:")
    fun tells(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val fandom = row.getValue("fandom")!!
            if ("description" in row)
                sent(source, "https://$source.example/fandoms/$fandom", row["description"].orEmpty())
            if ("synonyms" in row || "above" in row) {
                val page = "${listed(row["synonyms"])}|${listed(row["above"])}|"
                sent(source, "https://$source.example/words/fandom/$fandom", page)
            }
        }

    /** The page [html] of the [url] sent as the extension sends it, read by the site [source]. */
    private fun sent(source: String, url: String, html: String) =
        assertEquals(source, captures.capturePage(CaptureRequest(url, html)).body!!.source, "the page $url read")

    private fun listed(keys: String?) = keys.orEmpty().split(", ").filter { it.isNotEmpty() }.joinToString(",")

    /** As a migration of a source's file keying the works anew leaves it: the works have it, no universe does. */
    @Given("the site's fandom {string} of {string} is left of no universe")
    fun unbound(key: String, source: String) {
        sites.unbind(SiteFandomRef(source, key))
        assertNull(refs.fandomUniverse(source, key))
    }

    @When("the background lets go of the sites' fandoms no work has")
    fun letGo() {
        wholly { unused.letGo(it) }
    }

    private companion object {
        const val NONE = "none"
        const val OWN = "a universe of its own"
    }
}
