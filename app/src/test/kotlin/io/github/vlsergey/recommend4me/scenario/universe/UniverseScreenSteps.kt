package io.github.vlsergey.recommend4me.scenario.universe

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DatabaseQuery
import io.github.vlsergey.recommend4me.api.model.UniverseInfo
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.universe.UniversesController
import io.github.vlsergey.recommend4me.universe.withUniverses
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * THE SCREEN OF A UNIVERSE AS THE USER READS IT, and the list of the universes: a row a fact and its value, the
 * universes of a fact named as [UniverseSteps] names them; the universes alike one, each with what the user said of the
 * two.
 */
class UniverseScreenSteps(
    private val universes: UniversesController,
    private val refs: UniverseSteps,
    private val stores: Stores,
    private val search: SearchController,
    private val queries: DatabaseQueries,
) {
    private fun page(query: String? = null, values: List<String>? = null, entries: Boolean? = null) =
        universes.listUniverses(query, values, null, entries, null, null, 0, LISTED).body!!

    /** The universes of the list of the fandoms of a site, or of none of them ([without]) and of an entry. */
    private fun siteList(with: String?, without: String?) =
        universes
            .listUniverses(
                null,
                null,
                null,
                without?.let { true },
                listOfNotNull(with),
                listOfNotNull(without),
                0,
                LISTED,
            )
            .body!!
            .universes
            .map { it.value }

    /**
     * What the screen and the list of the universes tell of the universe, a row a fact: its "name", its "name in the
     * list", whether it is "listed", "found by <a piece of its name>", "to pick for <site> by <a piece>"; its "entries"
     * of the catalogues ("<catalogue>:<entry>"), the "entry name" of the catalogue, the "entry named by the user", the
     * "entries said" in it, the "statements asked" of it, whether the "entry read" or the catalogue was silent, the
     * languages it was "entry asked in"; whether its "characters read", the "characters kept"; its "fandoms" ("<key> of
     * <site>"), the "works of the fandom <key>", the "description of the fandom <key>"; the universes it is "under" and
     * "above"; whether "listed of an entry, with no fandom of <site>", "listed of a fandom of <site>".
     */
    @Then("the universe {string} shows:")
    fun shows(ref: String, rows: DataTable) {
        val value = refs.valueOf(ref)
        rows.asLists().drop(1).forEach { (fact, expected) ->
            val wanted = expected.orEmpty()
            val told = told(value, fact!!, wanted)
            if (fact == "under" || fact == "above") assertEquals(valuesOf(wanted), told, fact)
            else assertEquals(wanted, told, fact)
        }
    }

    /** The values of the universes named by commas; none of "none". */
    private fun valuesOf(refList: String) =
        refList.split(", ").filter { it != NONE }.map { refs.valueOf(it) }.sorted().joinToString(", ")

    private fun told(value: String, fact: String, expected: String): String =
        when {
            fact == "listed" -> listed(value)
            fact.startsWith(FOUND) -> yes(page(query = fact.removePrefix(FOUND)).universes.any { it.value == value })
            PICKED.matches(fact) -> picked(value, PICKED.matchEntire(fact)!!.destructured.toList())
            WITHOUT.matches(fact) -> yes(value in siteList(null, WITHOUT.matchEntire(fact)!!.groupValues[1]))
            WITH.matches(fact) -> yes(value in siteList(WITH.matchEntire(fact)!!.groupValues[1], null))
            fact.startsWith("entry") || fact in ENTRY_FACTS -> entryFact(value, fact)
            else -> screenFact(universes.getUniverse(value).body!!, fact, expected)
        }

    /** Shown on its screen and alone in the list by its value; of none, refused as no such universe. */
    private fun listed(value: String): String {
        val one = runCatching { universes.getUniverse(value) }
        val refused = one.exceptionOrNull()
        if (refused != null) {
            assertEquals(Refusal.NO_SUCH_UNIVERSE, (refused as Refused).refusal)
            val kept = FandomRepository.idOf(value)?.let { stores.withUniverses().first().universes.fandoms.exists(it) }
            return if (kept == true) "kept, not shown" else "no"
        }
        val listed = page(values = listOf(value))
        return yes(listed.universes.map { it.value } == listOf(value) && listed.total == 1)
    }

    private fun picked(value: String, siteAndPiece: List<String>): String {
        val (site, piece) = siteAndPiece
        return yes(
            search.listFacetValues(site, UniverseFacets.UNIVERSE, piece, FOUND_AT_ONCE).body!!.any { it.key == value }
        )
    }

    /** Of the one entry of a catalogue the universe is of, as the list of the universes shows it. */
    private fun entryFact(value: String, fact: String): String {
        val listed = page().universes.single { it.value == value }
        val entry = listed.propertyEntries.single()
        return when (fact) {
            "entry name" -> entry.catalogueName
            "entry named by the user" -> entry.localName ?: NONE
            "entries said" -> "${entry.total}"
            "entry read" -> if (entry.failedAt == null) "yes" else "no, the catalogue was silent"
            "statements asked" ->
                stores
                    .type(TYPE)!!
                    .universes
                    .findEntry(entry.catalogue, entry.entry)!!
                    .properties
                    .sorted()
                    .joinToString(", ")
            "entry asked in" -> askedIn(entry.catalogue, entry.entry)
            else -> error("no fact \"$fact\" of a universe")
        }
    }

    /** The languages the catalogue was asked in of the entry, as the database keeps them. */
    private fun askedIn(catalogue: String, entry: String): String {
        val sql = "SELECT languages FROM universe WHERE catalogue = '$catalogue' AND universe_id = '$entry'"
        val rows = queries.queryDatabase(DatabaseQuery(DICTIONARIES, sql)).body!!
        assertNull(rows.error)
        return rows.rows.single().single().orEmpty().split(',').joinToString(", ").ifEmpty { NONE }
    }

    private fun screenFact(info: UniverseInfo, fact: String, expected: String): String {
        val site = FANDOM_FACT.matchEntire(fact)?.destructured?.let { (what, key) -> what to key }
        return when {
            site != null -> fandomFact(info, site.first, site.second)
            fact == "name in the list" -> page().universes.single { it.value == info.value }.name
            else -> FACTS[fact]?.invoke(info) ?: error("no fact \"$fact\" of a universe ($expected)")
        }
    }

    private fun fandomFact(info: UniverseInfo, what: String, key: String): String {
        val fandom = info.sites.singleOrNull { it.key == key } ?: error("no fandom $key of ${info.sites}")
        return if (what == "works") "${fandom.works}" else fandom.description ?: NONE
    }

    /**
     * The universes alike the universe, a row one of them and what the user said of the two — "different", "merged",
     * "nothing" — or "not listed" of one not among them.
     */
    @Then("among the universes alike {string}:")
    fun alike(ref: String, rows: DataTable) {
        val alike = universes.listSimilarUniverses(refs.valueOf(ref), null, null, null, LISTED).body!!
        rows.asMaps().forEach { row ->
            val other = refs.valueOf(row.getValue("universe")!!)
            val relation = alike.find { it.value == other }?.relation
            assertEquals(row.getValue("relation"), RELATIONS[relation] ?: "$relation", "$alike")
        }
    }

    private companion object {
        const val TYPE = "books"
        const val DICTIONARIES = "dictionaries"
        const val NONE = "none"
        const val FOUND = "found by "
        val ENTRY_FACTS = setOf("entries said", "statements asked")

        /** The universes of a page of the list, and the alike ones, enough of the tests' own. */
        const val LISTED = 500

        /** The values found to pick at once. */
        const val FOUND_AT_ONCE = 10

        val PICKED = Regex("to pick for (\\S+) by (.+)")
        val WITHOUT = Regex("listed of an entry, with no fandom of (\\S+)")
        val WITH = Regex("listed of a fandom of (\\S+)")
        val FANDOM_FACT = Regex("(works|description) of the fandom (.+)")

        fun yes(it: Boolean) = if (it) "yes" else "no"

        val FACTS: Map<String, (UniverseInfo) -> String> =
            mapOf(
                "name" to { it.name },
                "entries" to
                    { u ->
                        u.propertyEntries.joinToString(", ") { "${it.catalogue}:${it.entry}" }.ifEmpty { NONE }
                    },
                "characters read" to { yes(it.characters) },
                "characters kept" to { "${it.characterCount}" },
                "fandoms" to { u -> u.sites.map { "${it.key} of ${it.source}" }.sorted().joinToString(", ") },
                "under" to { it.parents.sorted().joinToString(", ") },
                "above" to { it.children.sorted().joinToString(", ") },
            )

        val RELATIONS =
            mapOf(
                null to "not listed",
                UniverseRelation.DIFFERENT to "different",
                UniverseRelation.MERGED to "merged",
                UniverseRelation.NONE to "nothing",
            )
    }
}
