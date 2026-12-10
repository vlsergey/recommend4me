package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.api.model.UniverseCharacters
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.api.model.UniverseKeyRef
import io.github.vlsergey.recommend4me.api.model.UniverseName
import io.github.vlsergey.recommend4me.api.model.UniversePage
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.universe.EntryBindingsController
import io.github.vlsergey.recommend4me.universe.UniversesController
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

/**
 * THE UNIVERSES AS THE USER NAMES THEM IN A SCENARIO, and what the user does on the screen of one. A universe is named
 * by the entry of a catalogue it was added of ("U1 of fake"), by a site's fandom bound to it ("fandom hp of
 * universesite"), by a word a table of the fandoms noted it by ([FandomSteps]), or by its value as it is ("u:999999").
 * On its screen the user adds it of its entry, names it, has its characters read or not, asks for it anew, takes it off
 * its entry — told first what goes —, and says what it is to another: merged into it, under it, apart from it.
 */
class UniverseSteps(
    private val universes: UniversesController,
    private val bindings: EntryBindingsController,
    private val catalogue: SitePlugins.FakeCatalogue,
) {
    /** The universe each entry was added as: catalogue and entry to the universe's value. */
    private val added = HashMap<Pair<String, String>, String>()

    /** The universes noted by a word of the scenario's own. */
    private val noted = HashMap<String, String>()

    /** The value of the universe the [ref] names; none of a fandom bound to no universe, or of a word noted of none. */
    fun valueOrNull(ref: String): String? {
        val fandom = FANDOM.matchEntire(ref)?.destructured
        if (fandom != null) return fandomUniverse(fandom.component2(), fandom.component1())
        val entry = ENTRY.matchEntire(ref)?.destructured?.let { (entry, catalogue) -> added[catalogue to entry] }
        return entry ?: noted[ref] ?: ref.takeIf { ':' in it && ' ' !in it }
    }

    /** The value of the universe the [ref] names. */
    fun valueOf(ref: String): String = assertNotNull(valueOrNull(ref), "no universe \"$ref\"")

    /**
     * The universe the site's fandom [key] of [source] is bound to, as the list of the universes with a fandom of the
     * site shows it, page after page; none of one bound to none.
     */
    fun fandomUniverse(source: String, key: String): String? {
        val first = withFandoms(source, 0)
        val pages = (first.total + LISTED - 1) / LISTED
        return (0 until pages)
            .asSequence()
            .flatMap { p -> (if (p == 0) first else withFandoms(source, p * LISTED)).universes }
            .firstOrNull { u -> u.sites.any { it.source == source && it.key == key } }
            ?.value
    }

    private fun withFandoms(source: String, offset: Int): UniversePage =
        universes.listUniverses(null, null, null, null, listOf(source), null, offset, LISTED).body!!

    /** The universe [value] noted by the [word]: noted of it before, the same; else noted now. */
    fun note(word: String, value: String) {
        assertEquals(noted.getOrPut(word) { value }, value, "the universe \"$word\"")
    }

    /** The universe added of the entry: added before, the same one. */
    @When("the user adds the universe {string} of {string}")
    fun adds(universe: String, catalogue: String) {
        val value = universes.addUniverse(UniverseRef(catalogue, universe)).body!!.value
        added.put(catalogue to universe, value)?.let { assertEquals(it, value, "$universe of $catalogue added again") }
    }

    /**
     * The universe of the catalogue read again while the catalogue lists the [character] of it no more, as an entry
     * Wikidata takes out of a universe; listed again after.
     */
    @When("the user adds the universe {string} of {string} again, its character {string} no more listed")
    fun addsWithout(universe: String, catalogue: String, character: String) {
        this.catalogue.unlisted = setOf(character)
        try {
            adds(universe, catalogue)
        } finally {
            this.catalogue.unlisted = emptySet()
        }
    }

    /** The catalogue does not answer of the universe: not added, the user told the catalogue is silent (502). */
    @Then("adding the universe {string} of {string} is refused: the catalogue is silent")
    fun refusedSilent(universe: String, catalogue: String) {
        val refused = assertFailsWith<Refused> { universes.addUniverse(UniverseRef(catalogue, universe)) }
        assertEquals(Refusal.CATALOGUE_SILENT, refused.refusal)
    }

    /** The catalogue does not answer of the universe, the user told the catalogue is silent and what it said. */
    @Then("adding the universe {string} of {string} is refused: the catalogue is silent, telling {string}")
    fun refusedSilentTelling(universe: String, catalogue: String, told: String) {
        val refused = assertFailsWith<Refused> { universes.addUniverse(UniverseRef(catalogue, universe)) }
        assertEquals(Refusal.CATALOGUE_SILENT, refused.refusal)
        assertContains(refused.message.orEmpty(), told)
    }

    /** The user's own name of the universe; blank, the user's name taken back. */
    @When("the user names the universe {string} {string}")
    fun names(ref: String, name: String) {
        universes.nameUniverse(UniverseName(valueOf(ref), name.ifBlank { null }))
    }

    /** The characters of the universe read (on) or not (off): of none, its entries alone read of the catalogue anew. */
    @When("the user turns the characters of the universe {string} {word}")
    fun turns(ref: String, way: String) {
        val read = mapOf("on" to true, "off" to false).getValue(way)
        assertEquals(read, universes.chooseUniverseCharacters(UniverseCharacters(valueOf(ref), read)).body!!.characters)
    }

    @When("the user asks for the universe {string} anew")
    fun anew(ref: String) =
        assertEquals(200, universes.refreshUniverse(UniverseKeyRef(valueOf(ref))).statusCode.value())

    /** The entries the universe is of, as its screen lists them: catalogue and entry. */
    fun entriesOf(ref: String) =
        universes.getUniverse(valueOf(ref)).body!!.propertyEntries.map { it.catalogue to it.entry }

    /**
     * Taking the universe off its entry — its last — refused unconfirmed; the user told first what it takes, a row a
     * fact: "characters going" no other entry has, the "answers going" on them and their pairings, the "works answered
     * on", the "characters staying" of other entries.
     */
    @Then("taking the universe {string} off its entry asks first:")
    fun asksFirst(ref: String, rows: DataTable) {
        val value = valueOf(ref)
        val (catalogue, entry) = entriesOf(ref).single()
        val told = bindings.getUniverseEntryRemoval(value, catalogue, entry).body!!
        assertEquals(true, told.removed, "$told")
        val facts =
            mapOf(
                "characters going" to told.characters,
                "answers going" to told.answers,
                "works answered on" to told.works,
                "characters staying" to told.elsewhere,
            )
        rows.asLists().drop(1).forEach { (fact, number) ->
            assertEquals(number, "${facts[fact] ?: error("no fact \"$fact\" of a removal: $facts")}", fact)
        }
        val refused =
            assertFailsWith<Refused> {
                bindings.bindUniverseEntry(UniverseEntryBinding(value, catalogue, entry, false, false))
            }
        assertEquals(Refusal.ENTRY_REMOVAL_UNCONFIRMED, refused.refusal)
    }

    /** The universe bound to one more entry of the catalogue, as the screen of the universe binds one found. */
    @When("the user binds the universe {string} to the entry {string} of {string}")
    fun binds(ref: String, entry: String, catalogue: String) {
        bindings.bindUniverseEntry(UniverseEntryBinding(valueOf(ref), catalogue, entry, true, false))
    }

    /** The universe taken off one of its entries the entry has another universe of: nothing asked, nothing goes. */
    @When("the user takes the universe {string} off the entry {string} of {string}")
    fun takenOffEntry(ref: String, entry: String, catalogue: String) {
        bindings.bindUniverseEntry(UniverseEntryBinding(valueOf(ref), catalogue, entry, false, false))
    }

    @When("the user takes the universe {string} off its entry, confirmed")
    fun takenOff(ref: String) {
        val value = valueOf(ref)
        entriesOf(ref).forEach { (catalogue, entry) ->
            bindings.bindUniverseEntry(UniverseEntryBinding(value, catalogue, entry, false, true))
        }
    }

    /**
     * What the user says a universe is to another, a row a word: "merged into" the other, "under" it, "not under" it,
     * "apart from" it; one refused, the key of the refusal in the column "refused".
     */
    @When("the user relates the universes:")
    fun relates(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val universe = valueOf(row.getValue("universe")!!)
            val other = valueOf(row.getValue("other")!!)
            val request =
                when (val relation = row.getValue("relation")) {
                    "merged into" -> UniverseRelationRequest(other, universe, UniverseRelation.MERGED)
                    "under" -> UniverseRelationRequest(other, universe, UniverseRelation.CHILD)
                    "not under" -> UniverseRelationRequest(other, universe, UniverseRelation.NONE)
                    "apart from" -> UniverseRelationRequest(universe, other, UniverseRelation.DIFFERENT)
                    else -> error("no relation \"$relation\"")
                }
            val refusal = row["refused"].orEmpty()
            if (refusal.isNotEmpty())
                assertEquals(refusal, assertFailsWith<Refused> { universes.relateUniverses(request) }.refusal.code)
            else assertEquals(request.universe, universes.relateUniverses(request).body!!.value)
        }

    private companion object {
        /** The universes of a page of the list. */
        const val LISTED = 500

        val FANDOM = Regex("fandom (.+) of (\\S+)")
        val ENTRY = Regex("(\\S+) of (\\S+)")
    }
}
