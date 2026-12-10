package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CharacterInfo
import io.github.vlsergey.recommend4me.api.model.CharacterOriginal
import io.github.vlsergey.recommend4me.api.model.FoundUniverse
import io.github.vlsergey.recommend4me.api.model.Inclusion
import io.github.vlsergey.recommend4me.api.model.LocalName
import io.github.vlsergey.recommend4me.api.model.SameCharacter
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scenario.site.SiteSource
import io.github.vlsergey.recommend4me.universe.SameCharactersController
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import kotlin.test.assertEquals

/**
 * THE ENTRIES OF THE CATALOGUES: found by the button of the universes, their characters and the classes of them as the
 * screen of a universe lists them, the user's word on a class or an entry and the user's own name of an entry; what a
 * new version of a site's plugin asks the catalogue of every character — the site's as installed again after it.
 */
class EntrySteps(
    private val entries: UniverseEntriesController,
    private val same: SameCharactersController,
    private val refs: UniverseSteps,
    private val plugins: Plugins,
) {
    /** The site whose plugin a scenario made ask the catalogues of more: what it asks as installed after it. */
    private var upgraded: SiteSource? = null

    /**
     * The entries found by the name, every one a row: its "catalogue", "entry", "name", and the "universe" it is bound
     * to — the columns of the table alone compared.
     */
    @Then("looking for the universes named {string} finds:")
    fun finds(name: String, rows: DataTable) {
        val found = entries.searchUniverses(name).body!!
        val wanted = rows.asMaps()
        assertEquals(wanted.map { it["entry"] }, found.map { it.universe }, "$found")
        wanted.zip(found).forEach { (row, one) -> assertFound(row, one) }
    }

    @Then("looking for the universes named {string} finds, among others:")
    fun findsAmong(name: String, rows: DataTable) {
        val found = entries.searchUniverses(name).body!!
        rows.asMaps().forEach { row ->
            val one = found.find { it.catalogue == row["catalogue"] && it.universe == row["entry"] }
            assertFound(row, one ?: throw AssertionError("${row["entry"]} among $found"))
        }
    }

    private fun assertFound(row: Map<String?, String?>, found: FoundUniverse) {
        val shown =
            mapOf(
                "catalogue" to found.catalogue,
                "entry" to found.universe,
                "name" to found.name,
                "universe" to (found.bound ?: NONE),
            )
        row.forEach { (column, value) ->
            val wanted = if (column == "universe" && value != NONE) refs.valueOf(value!!) else value.orEmpty()
            assertEquals(wanted, shown[column], "$column of $found")
        }
    }

    /**
     * The characters of the entry, every one a row in the order listed — none of a table of its header alone: its
     * "character", "names", "classes", whether "kept", the "user's word" on it (kept, left out, none), the entry it is
     * "the same as" (none), the one it is "shown as" (none), the pair "parted or merged by" the user or the catalogue
     * (none of no pair), the "original" of a version (none), the version "parted or merged by" the user or the
     * catalogue (none of no version); the columns of the table alone compared.
     */
    @Then("the entry {string} of {string} shows its characters:")
    fun characters(entry: String, catalogue: String, rows: DataTable) {
        val listed = entries.listCharacters(catalogue, entry).body!!
        val wanted = rows.asMaps()
        assertEquals(wanted.map { it["character"] }, listed.map { it.character }, "$listed")
        wanted.zip(listed).forEach { (row, character) -> assertCharacter(row, character) }
    }

    /** The rows among the characters of the entry, each found by its "character" or by one of its "name"s. */
    @Then("the entry {string} of {string} shows among its characters:")
    fun charactersAmong(entry: String, catalogue: String, rows: DataTable) {
        val listed = entries.listCharacters(catalogue, entry).body!!
        rows.asMaps().forEach { row ->
            val one = listed.find { c -> c.character == row["character"] || row["name"]?.let { it in c.names } == true }
            assertCharacter(row, one ?: throw AssertionError("$row among $listed"))
        }
    }

    private fun assertCharacter(row: Map<String?, String?>, c: CharacterInfo) = row.forEach { (column, value) ->
        val shown =
            if (column == "name") value.takeIf { it in c.names }
            else COLUMNS[column]?.invoke(c) ?: error("no column \"$column\" of a character")
        assertEquals(value.orEmpty(), shown, "$column of $c")
    }

    /** The classes of the entries of the entry, every one a row: "class", "name", whether "kept", "entries" of it. */
    @Then("the entry {string} of {string} shows its classes:")
    fun classes(entry: String, catalogue: String, rows: DataTable) {
        val listed = entries.listUniverseClasses(catalogue, entry).body!!
        val shown = listed.map { listOf(it.propertyClass, it.name, if (it.included) "yes" else "no", "${it.count}") }
        assertEquals(rows.asLists().drop(1), shown)
    }

    /**
     * The user's word on a "class" of the entries of the entry, or on a "character" of it, a row a word: "keep", "leave
     * out", "taken back".
     */
    @When("the user answers on the entry {string} of {string}:")
    fun answers(entry: String, catalogue: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val propertyClass = row["class"].orEmpty()
            val character = row["character"].orEmpty()
            val answer = row.getValue("answer")
            when {
                propertyClass.isNotEmpty() && answer == BACK ->
                    entries.resetUniverseClass(catalogue, entry, propertyClass)
                propertyClass.isNotEmpty() ->
                    entries.chooseUniverseClass(catalogue, entry, propertyClass, Inclusion(answer == KEEP))
                answer == BACK -> entries.resetUniverseEntry(catalogue, entry, character)
                else -> entries.chooseUniverseEntry(catalogue, entry, character, Inclusion(answer == KEEP))
            }
        }

    /**
     * The user's word on the pair of one character the entry [character] of the entry is of: "is the character" — the
     * other merged into it —, "and its pair are two", "taken back" (the catalogue decides).
     */
    @When("the user says the character {string} of the entry {string} of {string} {}")
    fun same(character: String, entry: String, catalogue: String, word: String) {
        when (word) {
            "is the character" -> same.chooseSameCharacter(catalogue, entry, character, SameCharacter(character))
            "and its pair are two" -> same.chooseSameCharacter(catalogue, entry, character, SameCharacter(null))
            "taken back" -> same.resetSameCharacter(catalogue, entry, character)
            else -> error("no word \"$word\" on a pair of one character")
        }
    }

    /**
     * The user's word on the version [character] of the entry and its original: "is one with its original", "and its
     * original are two", "taken back" (the catalogue decides).
     */
    @When("the user says the version {string} of the entry {string} of {string} {}")
    fun version(character: String, entry: String, catalogue: String, word: String) {
        when (word) {
            "is one with its original" ->
                same.chooseCharacterOriginal(catalogue, entry, character, CharacterOriginal(true))
            "and its original are two" ->
                same.chooseCharacterOriginal(catalogue, entry, character, CharacterOriginal(false))
            "taken back" -> same.resetCharacterOriginal(catalogue, entry, character)
            else -> error("no word \"$word\" on a version")
        }
    }

    /** The user's own name of an entry — a character's, a universe's — over the catalogue's; blank, taken back. */
    @When("the user names the entry {string} of {string} {string}")
    fun names(entry: String, catalogue: String, name: String) {
        entries.nameUniverseEntry(catalogue, entry, LocalName(name.ifBlank { null }))
    }

    /**
     * An outer change: a new version of the plugin of the site [source] installed, asking the [catalogue] for the
     * [statement] of every character besides — the entries asked otherwise before asked again at the next start.
     */
    @Given(
        "the plugin of the site {string}, in a new version, asks {string} for the statement {string} of every " +
            "character"
    )
    fun upgraded(source: String, catalogue: String, statement: String) {
        val site = plugins.sources.first { it.id == source } as SiteSource
        site.catalogueProperties = SiteSource.STATED + (catalogue to setOf(statement))
        upgraded = site
    }

    @After
    fun installedAgain() {
        upgraded?.catalogueProperties = SiteSource.STATED
        upgraded = null
    }

    private companion object {
        const val NONE = "none"
        const val KEEP = "keep"
        const val BACK = "taken back"

        val WORDS = mapOf(true to "kept", false to "left out", null to NONE)
        val SAID_BY = mapOf(true to "the user", false to "the catalogue", null to NONE)

        /** What a column of a character but its name shows of it. */
        val COLUMNS: Map<String, (CharacterInfo) -> String> =
            mapOf(
                "character" to { c -> c.character },
                "names" to { c -> c.names.joinToString(", ") },
                "classes" to { c -> c.classes.joinToString(", ") },
                "kept" to { c -> if (c.included) "yes" else "no" },
                "user's word" to { c -> WORDS.getValue(c.choice) },
                "the same as" to { c -> c.sameAs ?: NONE },
                "shown as" to { c -> c.main ?: NONE },
                "parted or merged by" to { c -> SAID_BY.getValue(c.sameChosen) },
                "original" to { c -> c.original ?: NONE },
                "version parted or merged by" to { c -> SAID_BY.getValue(c.originalChosen) },
                "merged into" to { c -> c.mergedInto?.name ?: NONE },
            )
    }
}
