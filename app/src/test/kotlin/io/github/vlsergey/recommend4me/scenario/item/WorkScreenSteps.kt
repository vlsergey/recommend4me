package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A field of a work as its screen shows it: every value a row — its name as shown, and its marks as the screen tells
 * them: "added", "confirmed" or "crossed out" by the user's answer, "↑" a tag above one of the work's ("↑ by an answer"
 * of one the user said), "site" the site gives it, "by <word>" drafted of the site's word, "model" the model gives it,
 * "offered" offered to answer on, "likely" or "unlikely" by its chance.
 */
class WorkScreenSteps(private val stores: Stores, private val items: ItemsController) {
    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /**
     * What the work's screen shows of it, a row a fact and its value: its "title", "link", "grade", "interest" (yes,
     * no, none), "cover" ("<work> of <site>", none), "pictures", "chapters", "first chapter", "reviews", "review <id>
     * by", the "authors" its site names and the user's "marks on its site".
     */
    @Then("the work {string} of {string} shows:")
    fun showsFacts(work: String, source: String, rows: DataTable) {
        val facts = facts(work, source)
        rows.asLists().forEach { (fact, value) ->
            assertEquals(value.orEmpty(), facts[fact] ?: error("no fact \"$fact\" of a work's screen: $facts"), fact)
        }
    }

    /**
     * What the work's site says of it on its tab of the screen, a row a field and its value: a field of values their
     * names by commas, a number — of a yes or a no ("commentsClosed") "yes" or "no", as the screen words it —, a text;
     * "none" of one it says nothing of.
     */
    @Then("the site of the work {string} of {string} says:")
    fun siteSays(work: String, source: String, rows: DataTable) {
        val said = said(work, source)
        rows.asLists().forEach { (field, value) ->
            val told = said[field] ?: NONE
            val numbers = listOf(value.orEmpty(), told).map { it.toDoubleOrNull() }
            if (numbers.all { it != null }) assertEquals(numbers[0], numbers[1], field)
            else assertEquals(value.orEmpty(), told, field)
        }
    }

    /** Of a field of values, the values the work's site says it has, among others. */
    @Then("the site of the work {string} of {string} says, among others:")
    fun siteSaysAmong(work: String, source: String, rows: DataTable) {
        val said = said(work, source)
        rows.asLists().forEach { (field, value) ->
            val told = said[field].orEmpty().split(", ")
            assertTrue(value.orEmpty().split(", ").all { it in told }, "$field: $told")
        }
    }

    private fun facts(work: String, source: String): Map<String, String> {
        val id = idOf(source, work)
        val screen = items.getItem(source, id).body!!
        val summary = screen.summary
        val parts = screen.parts.sortedWith(Comparator.comparingInt { it.position })
        return mapOf(
            "title" to summary.title,
            "unavailable" to (summary.unavailable?.name ?: NONE),
            "site unavailable" to
                (screen.sites.find { it.source == source && it.item == id }?.unavailable?.name ?: NONE),
            "link" to (summary.url ?: NONE),
            "grade" to (summary.grade?.toString() ?: NONE),
            "interest" to InterestWords.wordOf(summary.interest, NONE),
            "cover" to
                (summary.cover?.let { "${stores.source(it.source)!!.items.find(it.item)!!.siteId} of ${it.source}" }
                    ?: NONE),
            "pictures" to "${summary.pictureCount}",
            "chapters" to "${parts.size}",
            "first chapter" to (parts.firstOrNull()?.title ?: NONE),
            "reviews" to "${screen.reviewCount ?: screen.reviews.size}",
            "authors" to (screen.sites.find { it.source == source }?.authors?.joinToString(", ") ?: NONE),
            "marks on its site" to
                summary.signals.orEmpty().toSortedMap().entries.joinToString(", ") { "${it.key} ${it.value}" },
        ) + screen.reviews.associate { "review ${it.reviewId} by" to it.author.orEmpty() }
    }

    private fun said(work: String, source: String): Map<String, String> {
        val site = items.getItem(source, idOf(source, work)).body!!.sites.single { it.source == source }
        return site.facets.associate { it.key to it.names.joinToString(", ").ifEmpty { NONE } } +
            site.numbers.associate {
                it.key to
                    when {
                        !it.yesNo -> it.value.toString()
                        it.value >= 1 -> "yes"
                        it.value <= 0 -> "no"
                        else -> "some"
                    }
            } +
            site.texts.associate { it.key to it.content }
    }

    /**
     * The field's every value, in the order shown, each of its every mark — of a table of one column its names alone.
     */
    @Then("the work {string} of {string} shows its {word}:")
    fun shows(work: String, source: String, field: String, rows: DataTable) {
        val marked = rows.width() > 1
        val shown =
            shown(work, source, field).map { (name, marks) -> name to if (marked) marks.joinToString(", ") else "" }
        assertEquals(expected(rows), shown)
    }

    /** The values of the rows among the field's, in their order, each of the marks the row names at least. */
    @Then("the work {string} of {string} shows among its {word}:")
    fun showsAmong(work: String, source: String, field: String, rows: DataTable) {
        val shown = shown(work, source, field)
        var at = -1
        expected(rows).forEach { (name, marks) ->
            val found = shown.withIndex().firstOrNull { (i, v) -> i > at && v.first.equals(name, ignoreCase = true) }
            val value = found ?: throw AssertionError("$name after the ${at + 1}th of $shown")
            val wanted = marks.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            assertTrue(value.value.second.containsAll(wanted), "$name of the marks $wanted: $shown")
            at = value.index
        }
    }

    /** No value of the rows' names among the field's. */
    @Then("the work {string} of {string} shows none of its {word}:")
    fun showsNone(work: String, source: String, field: String, names: List<String>) {
        val shown = shown(work, source, field).map { it.first.lowercase() }
        assertTrue(names.none { it.lowercase() in shown }, "none of $names among $shown")
    }

    private fun expected(rows: DataTable) = rows.asLists().map { (it[0].orEmpty()) to (it.getOrNull(1).orEmpty()) }

    /** The field's values as the work's screen shows them, each with its marks. */
    fun shown(work: String, source: String, field: String): List<Pair<String, List<String>>> {
        val facet = items.getItemFacets(source, idOf(source, work)).body!!.find { it.facet == field }
        return facet?.propertyValues.orEmpty().map { (it.name.ifBlank { it.nameKey.orEmpty() }) to marks(it) }
    }

    private fun marks(v: FacetValueInfo): List<String> =
        listOfNotNull(
            when (v.corrected) {
                FacetValueInfo.Corrected.ADDED -> "added"
                FacetValueInfo.Corrected.CONFIRMED -> "confirmed"
                FacetValueInfo.Corrected.REMOVED -> "crossed out"
                null -> null
            },
            if (v.impliedByAnswer == true) "↑ by an answer" else "↑".takeIf { v.implied == true },
            "site".takeIf { v.fromSite == true },
            v.draftedFrom?.let { "by $it" },
            "model".takeIf { v.inferred == true },
            "offered".takeIf { v.offered == true },
            when (v.likely) {
                true -> "likely"
                false -> "unlikely"
                null -> null
            },
        )

    private companion object {
        /** What a screen tells of a fact it has nothing of. */
        const val NONE = "none"
    }
}
