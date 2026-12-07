package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.DuplicateWork
import io.github.vlsergey.recommend4me.api.model.PairCell
import io.github.vlsergey.recommend4me.api.model.PairRow
import io.github.vlsergey.recommend4me.api.model.SizeNumber
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.duplicate.LoosePairs
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.wholly
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Two works compared as the window of a pair shows them — field by field side by side, each compared by what they share
 * —, the pairs of a work on its screen, and what the search of the duplicates kept of a pair.
 */
class PairWindowSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val items: ItemsController,
    private val listIndexes: ListIndexes,
) {
    /** A work named "<work> of <site>". */
    private fun keyOf(named: String) = keyOf(named.substringAfterLast(" of "), named.substringBeforeLast(" of "))

    private fun keyOf(source: String, work: String) =
        ItemKey(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))

    private fun window(type: String, a: ItemKey, b: ItemKey) =
        duplicates.getDuplicatePair(type, a.source, a.id, b.source, b.id).body!!

    /**
     * The window of the pair, asked either way round, a row a field — its key as the window names it ("title", "tags",
     * "authors", "siteFandoms", "universeLine"…), "work" the two works, "words" and "characters" their sizes — and what
     * it shows of the "first" and of the "second" work ("none" of nothing; of a size its number as the site states it,
     * "stated", "worked out" or "<a> to <b> worked out"), and what the two are "compared by": the kinds of the
     * measures, lower case, "alike" of a measure of one but for the last digits.
     */
    @Then("the pair of works {string} and {string} of {string} shows side by side:")
    fun sideBySide(a: String, b: String, type: String, rows: DataTable) {
        val (x, y) = keyOf(a) to keyOf(b)
        val shown = fields(window(type, x, y))
        assertEquals(shown, fields(window(type, y, x)), "either way round")
        rows.asMaps().forEach { row ->
            val field = row["field"] ?: error("no field: $row")
            val cells = shown[field] ?: error("no field $field of the window: ${shown.keys}")
            row.filterKeys { it != "field" }
                .forEach { (column, value) ->
                    val told = cells[column] ?: error("no column $column")
                    assertTrue(matches(value.orEmpty(), told), "$field, $column: \"$value\" of \"$told\"")
                }
        }
    }

    /** What the window shows, by the field: the two cells and the measures. */
    private fun fields(pair: DuplicatePair): Map<String, Map<String, String>> {
        val size = pair.rows.firstOrNull { it.key == SIZE }
        return mapOf("work" to mapOf(FIRST to named(pair.first), SECOND to named(pair.second), BY to "")) +
            pair.rows.associate { r ->
                val titled = r.show == PairRow.Show.TITLE
                val first = if (titled) pair.first.title else cellOf(r.first)
                val second = if (titled) pair.second.title else cellOf(r.second)
                r.key to mapOf(FIRST to first, SECOND to second, BY to measured(r))
            } +
            listOfNotNull(
                size?.let { "words" to sizes(it, { c -> c?.words }) },
                size?.let { "characters" to sizes(it, { c -> c?.chars }) },
            )
    }

    private fun named(w: DuplicateWork) = "${stores.source(w.source)!!.items.find(w.item)!!.siteId} of ${w.source}"

    private fun cellOf(cell: PairCell?): String =
        cell?.text ?: cell?.propertyValues?.joinToString(", ") { it.name.ifBlank { it.nameKey.orEmpty() } } ?: NONE

    private fun measured(row: PairRow): String =
        row.measures.joinToString(", ") { m ->
            m.kind.name.lowercase().replace('_', ' ') +
                (if ((m.value?.toDouble() ?: 0.0) >= 1 - ALIKE) " alike" else "") +
                (m.kin?.said?.let { " said ${it.name.lowercase()}" } ?: "")
        }

    private fun sizes(row: PairRow, of: (PairCell?) -> SizeNumber?) =
        mapOf(FIRST to sizeOf(of(row.first)), SECOND to sizeOf(of(row.second)), BY to measured(row))

    private fun sizeOf(n: SizeNumber?) = n?.let { "${if (it.stated) STATED else WORKED_OUT} ${it.value}" } ?: NONE

    /** Whether the [told] of a cell is what a row [expected]: of a size, by its forms. */
    private fun matches(expected: String, told: String): Boolean {
        val range = RANGE.matchEntire(expected)
        val number = told.substringAfterLast(' ').toDoubleOrNull()
        return when {
            expected == STATED || expected == WORKED_OUT -> told.startsWith("$expected ")
            range != null ->
                told.startsWith("$WORKED_OUT ") &&
                    number != null &&
                    number in range.groupValues[1].toDouble()..range.groupValues[2].toDouble()
            expected.toDoubleOrNull() != null -> told.startsWith("$STATED ") && number == expected.toDouble()
            else -> expected == told
        }
    }

    /**
     * The pair the search kept of the two works is the pair its window works out of two works no search kept — its
     * title, the values compared, the authors —, read of what the list holds of the two works' tags, how rare each of
     * the first's tags is kept by the search.
     */
    @Then(
        "the search of the duplicates of {string} kept the pair of works {string} and {string} as its window works " +
            "it out"
    )
    fun keptLoose(type: String, a: String, b: String) {
        val t = stores.type(type)!!
        val (first, second) = keyOf(a) to keyOf(b)
        val own = setOf(first, second)
        val listed = ListFacetValues.of(listIndexes.of(type), own.toList())
        assertTrue(listed.values.any { TAGS in it }, "the tags in the list: $listed")
        val pair = window(type, first, second)
        val tags =
            pair.rows.single { it.key == TAGS }.let { if (pair.first.source == first.source) it.first else it.second }
        val bound = t.tags.bindingsOf(first.source, tags?.propertyValues.orEmpty().map { it.name })
        assertTrue(bound.isNotEmpty(), "the tags of $a")
        bound.values.forEach {
            val key = "$TAGS:${TagRepository.key(it)}"
            assertTrue(t.duplicates.rarity.of(listOf(key)).isNotEmpty(), "how rare $key is")
        }
        val kept = buildList {
            wholly { reads -> t.duplicates.reads.forEach(reads) { add(it) } }
        }
            .first {
                setOf(it.first, it.second) == own
            }
        val worked =
            LoosePairs.candidate(t, t.duplicates.search()!!.encoder, kept.first, kept.second, listIndexes.of(type))!!
        assertEquals(kept.title, worked.title, ALIKE.toFloat())
        assertEquals(kept.facets.keys, worked.facets.keys)
        kept.facets.forEach { (k, v) -> assertEquals(v, worked.facets.getValue(k), ALIKE.toFloat(), k) }
        assertEquals(kept.sameAuthor, worked.sameAuthor)
    }

    @Then("the work {string} of {string} is paired with the work {string} of {string}")
    fun pairedWith(a: String, aSource: String, b: String, bSource: String) {
        val own = keyOf(aSource, a)
        val other = keyOf(bSource, b)
        val pairs = duplicates.getItemDuplicates(own.source, own.id).body!!
        assertTrue(
            pairs.any {
                ItemKey(it.second.source, it.second.item) == other || ItemKey(it.first.source, it.first.item) == other
            },
            "$pairs",
        )
    }

    /** The window of the work: every site's item of it, and the works related to it. */
    @Then("the screen of the work {string} of {string} shows it of the items {string}, related to {string}")
    fun screen(work: String, source: String, sites: String, relations: String) {
        val window = items.getItem(source, keyOf(source, work).id).body!!
        fun keys(works: String) = works.split(", ").filter { it.isNotEmpty() }.map { keyOf(it) }
        assertEquals(keys(sites).toSet(), window.sites.map { ItemKey(it.source, it.item) }.toSet())
        assertEquals(keys(relations), window.relations.map { ItemKey(it.source, it.item) })
    }

    @Then("the pairs of a work the site {string} has not are refused, alone or with the work {string} of {string}")
    fun noSuchWork(source: String, work: String, workSource: String) {
        val other = keyOf(workSource, work)
        assertNotFound(Refusal.NO_SUCH_ITEM) { duplicates.getItemDuplicates(source, ABSENT) }
        assertNotFound(Refusal.NO_SUCH_ITEM) {
            duplicates.getDuplicatePair(stores.typeOf(other.source).id, source, ABSENT, other.source, other.id)
        }
    }

    private companion object {
        const val TAGS = "tags"
        const val SIZE = "size"
        const val FIRST = "first"
        const val SECOND = "second"
        const val BY = "compared by"
        const val NONE = "none"
        const val STATED = "stated"
        const val WORKED_OUT = "worked out"

        /** A size worked out within a range: "<a> to <b> worked out". */
        val RANGE = Regex("(\\d+) to (\\d+) worked out")

        /** Alike but for the last digits. */
        const val ALIKE = 1e-3

        /** A number no work of the tests is. */
        const val ABSENT = Long.MAX_VALUE
    }
}
