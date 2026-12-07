package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.CharacterInfo
import io.github.vlsergey.recommend4me.api.model.DatabaseStatement
import io.github.vlsergey.recommend4me.api.model.FoundUniverse
import io.github.vlsergey.recommend4me.api.model.Inclusion
import io.github.vlsergey.recommend4me.api.model.LocalName
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.UniverseEntriesController
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * THE ENTRIES OF THE CATALOGUES: found by the button of the universes, their characters and the classes of them as the
 * screen of a universe lists them — the statements the site asked of the catalogue kept with them —, the user's word on
 * a class or an entry and the user's own name of an entry; an entry as an older version kept it, or as time left it.
 */
class EntrySteps(
    private val entries: UniverseEntriesController,
    private val refs: UniverseSteps,
    private val stores: Stores,
    private val queries: DatabaseQueries,
) {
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
     * "character", "names", "classes", whether "kept", the "user's word" on it (kept, left out, none), its "statements"
     * the site asked of the catalogue ("<property>: <values>"); the columns of the table alone compared.
     */
    @Then("the entry {string} of {string} shows its characters:")
    fun characters(entry: String, catalogue: String, rows: DataTable) {
        val listed = entries.listCharacters(catalogue, entry).body!!
        val wanted = rows.asMaps()
        assertEquals(wanted.map { it["character"] }, listed.map { it.character }, "$listed")
        wanted.zip(listed).forEach { (row, character) -> assertCharacter(row, character, catalogue, entry) }
    }

    /** The rows among the characters of the entry, each found by its "character" or by one of its "name"s. */
    @Then("the entry {string} of {string} shows among its characters:")
    fun charactersAmong(entry: String, catalogue: String, rows: DataTable) {
        val listed = entries.listCharacters(catalogue, entry).body!!
        rows.asMaps().forEach { row ->
            val one = listed.find { c -> c.character == row["character"] || row["name"]?.let { it in c.names } == true }
            assertCharacter(row, one ?: throw AssertionError("$row among $listed"), catalogue, entry)
        }
    }

    private fun assertCharacter(row: Map<String?, String?>, c: CharacterInfo, catalogue: String, entry: String) =
        row.forEach { (column, value) ->
            val shown =
                when (column) {
                    "character" -> c.character
                    "name" -> value.takeIf { it in c.names }
                    "names" -> c.names.joinToString(", ")
                    "classes" -> c.classes.joinToString(", ")
                    "kept" -> if (c.included) "yes" else "no"
                    "user's word" -> WORDS.getValue(c.choice)
                    "statements" -> statements(catalogue, entry, c.character)
                    else -> error("no column \"$column\" of a character")
                }
            assertEquals(value.orEmpty(), shown, "$column of $c")
        }

    /** What the catalogue stated of the character, of the statements the site asked: kept with it, none if not kept. */
    private fun statements(catalogue: String, entry: String, character: String) =
        stores
            .type(TYPE)!!
            .universes
            .entries
            .characters(catalogue, entry)
            .singleOrNull { it.id == character }
            ?.properties
            ?.entries
            ?.joinToString("; ") { (property, values) -> "$property: ${values.joinToString(", ")}" }
            .orEmpty()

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

    /** The user's own name of an entry — a character's, a universe's — over the catalogue's; blank, taken back. */
    @When("the user names the entry {string} of {string} {string}")
    fun names(entry: String, catalogue: String, name: String) {
        entries.nameUniverseEntry(catalogue, entry, LocalName(name.ifBlank { null }))
    }

    /** As an older version kept it: of no languages it was asked in. */
    @Given("the universe {string} was kept before the languages it was asked in were kept")
    fun keptBeforeLanguages(ref: String) {
        val (catalogue, entry) = refs.entriesOf(ref).single()
        run("UPDATE universe SET languages = NULL WHERE catalogue = '$catalogue' AND universe_id = '$entry'")
    }

    @When("{int} days pass since the catalogue was silent of the universe {string}")
    fun daysPass(days: Int, ref: String) {
        val (catalogue, entry) = refs.entriesOf(ref).single()
        run(
            "UPDATE universe SET failed_at = DATEADD(DAY, -$days, failed_at) " +
                "WHERE catalogue = '$catalogue' AND universe_id = '$entry'"
        )
    }

    private fun run(sql: String) {
        val written = queries.executeDatabase(DatabaseStatement(DICTIONARIES, sql)).body!!
        assertNull(written.error)
        assertTrue((written.rows ?: 0) > 0, sql)
    }

    private companion object {
        const val TYPE = "books"
        const val DICTIONARIES = "dictionaries"
        const val NONE = "none"
        const val KEEP = "keep"
        const val BACK = "taken back"

        val WORDS = mapOf(true to "kept", false to "left out", null to NONE)
    }
}
