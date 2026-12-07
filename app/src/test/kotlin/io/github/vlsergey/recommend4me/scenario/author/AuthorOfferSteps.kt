package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.AuthorOffer
import io.github.vlsergey.recommend4me.api.model.AuthorOfferRow
import io.github.vlsergey.recommend4me.api.model.AuthorPairRef
import io.github.vlsergey.recommend4me.api.model.AuthorPairRefs
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.api.model.AuthorWork
import io.github.vlsergey.recommend4me.author.AuthorOffersController
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.scenario.duplicate.PairWordSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The offers of two authors of the sites to be one person, as their screen shows them — a tab of the pairs only
 * offered, of those said different or partly one, or of every one, found by an author, by the sites of their works —,
 * and the card of one offer: the pairs of their works, the rest apart, each author with their page on the site, a work
 * with its other authors. Whatever is shown, no pair is of an author merged into another or of one author twice.
 */
class AuthorOfferSteps(
    private val stores: Stores,
    private val offerPages: AuthorOffersController,
    private val authors: AuthorsController,
) {
    /** The normalized author of an author of a site named "<key> of <site>". */
    private fun authorOf(named: String): Long {
        val source = named.substringAfterLast(" of ")
        val key = named.substringBeforeLast(" of ")
        return stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")
    }

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** What the screen is asked for: the tab, the author, the sites of either's works and those of neither's. */
    private data class Choice(val said: AuthorSaid, val author: Long?, val on: List<String>?, val off: List<String>?)

    /**
     * The choice by its parts, by "; ": "all", "offered", "said different", "said partly one"; "of the author <key> of
     * <site>"; "on the sites <a>, <b>" (of either's works), "off the sites <a>, <b>" (of neither's).
     */
    private fun choiceOf(chosen: String): Choice {
        val parts = chosen.split("; ")
        fun part(prefix: String) = parts.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
        val said = parts.firstNotNullOfOrNull { SAID[it] } ?: AuthorSaid.ALL
        return Choice(
            said,
            part("of the author ")?.let(::authorOf),
            part("on the sites ")?.split(", "),
            part("off the sites ")?.split(", "),
        )
    }

    /** Every row of every page of the type's offers chosen so. */
    private fun offers(type: String, c: Choice): List<AuthorOfferRow> =
        generateSequence(0) { it + PAGE }
            .map { offerPages.getAuthorOffers(type, c.said, c.author, c.on, c.off, it, PAGE).body!!.offers }
            .takeWhile { it.isNotEmpty() }
            .flatten()
            .toList()

    private fun facts(row: AuthorOfferRow) =
        mapOf(
            "said" to
                when (row.said) {
                    AuthorOfferRow.Said.DIFFERENT -> "different"
                    AuthorOfferRow.Said.PARTIAL -> "partly one"
                    null -> "nothing"
                },
            "said by" to (row.saidBy ?: PairWordSteps.THE_USER),
            "chance" to if (row.chance?.toDouble()?.let { it in 0.0..1.0 } == true) "told" else "none",
            "manners apart" to if (row.manner?.toDouble()?.let { it in 0.0..2.0 } == true) "told" else "none",
        )

    /**
     * The offers of the type chosen as [chosen] says, a row a pair of authors — `| first | second | listed | said |
     * said by | chance | manners apart |`; "chance" and "manners apart" "told" of one in its range. Of a table with the
     * column "chance" every pair chosen is of a chance, the likeliest first, the pairs listed in the order of the rows.
     */
    @Then("the offers of two authors of {string} chosen {string} show:")
    fun show(type: String, chosen: String, rows: DataTable) {
        shown(type, chosen, rows)
    }

    /** The same, the pairs listed every pair chosen. */
    @Then("the offers of two authors of {string} chosen {string} show only:")
    fun showOnly(type: String, chosen: String, rows: DataTable) {
        val (listed, offers) = shown(type, chosen, rows)
        assertEquals(listed.toSet(), offers.map { setOf(it.first, it.second) }.toSet())
    }

    /** The pairs of the rows listed, and every offer chosen. */
    private fun shown(type: String, chosen: String, rows: DataTable): Pair<List<Set<Long>>, List<AuthorOfferRow>> {
        val offers = offers(type, choiceOf(chosen))
        offers.forEach { assertTrue(it.first != it.second, "${it.first} paired with itself") }
        // Every author offered has a card of their own: none merged into another
        offers
            .flatMap { listOf(it.first, it.second) }
            .toSet()
            .forEach { assertEquals(it, authors.getAuthor(type, it).body!!.id, "the card of the author $it") }
        val pairs = offers.map { setOf(it.first, it.second) }
        val listed = ArrayList<Set<Long>>()
        val ordered = "chance" in rows.row(0)
        rows.asMaps().forEach { row ->
            val pair = setOf(authorOf(row["first"]!!), authorOf(row["second"]!!))
            val at = pairs.indexOf(pair)
            assertEquals(row["listed"] ?: "yes", if (at >= 0) "yes" else "no", "$row")
            if (at < 0) return@forEach
            assertTrue(!ordered || listed.all { pairs.indexOf(it) < at }, "$row in the order of the rows")
            listed += pair
            val told = facts(offers[at])
            row.filterKeys { it !in setOf("first", "second", "listed") }
                .forEach { (k, v) ->
                    assertEquals(v, told[k] ?: error("no column $k of an offer: $told"), "$k of $row")
                }
        }
        if (ordered) {
            val chances = offers.map { it.chance?.toDouble() ?: error("an offer of no chance") }
            assertEquals(chances.sortedDescending(), chances, "the likeliest first")
        }
        return listed to offers
    }

    /** The card of the offer of the two authors, read of its row of the offered; none when they are not offered. */
    private fun card(a: String, b: String): AuthorOffer? {
        val pair = setOf(authorOf(a), authorOf(b))
        val type = stores.typeOf(a.substringAfterLast(" of ")).id
        val row =
            offers(type, Choice(AuthorSaid.OFFERED, null, null, null)).firstOrNull {
                setOf(it.first, it.second) == pair
            }
        return row?.let {
            offerPages
                .readAuthorOfferCards(type, AuthorPairRefs(listOf(AuthorPairRef(it.first, it.second))))
                .body!!
                .single()
        }
    }

    private fun named(w: AuthorWork) = "${stores.source(w.source)!!.items.find(w.item)!!.siteId} of ${w.source}"

    /**
     * The card of the offer of the two authors, a row a fact: "offered", the "pairs of works" said one ("<work> of
     * <site> and <work> of <site>", by "; "), the "rest of the first" author's works, the "page of the first" and "of
     * the second" on their site, the "others of the first's work" and "of the second's work" of the one pair — "<key>
     * at <page>" by ", ", "none" of nothing.
     */
    @Then("the offer of the authors {string} and {string} shows:")
    fun card(a: String, b: String, rows: DataTable) {
        val card = card(a, b)
        val facts =
            if (card == null) mapOf("offered" to "no")
            else {
                val pair = card.pairs.singleOrNull()
                fun others(w: AuthorWork?) =
                    w?.others?.joinToString(", ") { "${it.author} at ${it.url}" }?.ifEmpty { null } ?: NONE
                mapOf(
                    "offered" to "yes",
                    "matching" to "${card.matching}",
                    "pairs of works" to card.pairs.joinToString("; ") { "${named(it.first)} and ${named(it.second)}" },
                    "rest of the first" to card.first.rest.joinToString(", ", transform = ::named),
                    "page of the first" to (card.first.sites.joinToString(", ") { it.url ?: NONE }),
                    "page of the second" to (card.second.sites.joinToString(", ") { it.url ?: NONE }),
                    "others of the first's work" to others(pair?.first),
                    "others of the second's work" to others(pair?.second),
                )
            }
        rows.asLists().forEach { (fact, value) ->
            assertEquals(value.orEmpty(), facts[fact] ?: error("no fact \"$fact\" of an offer: $facts"), fact)
        }
    }

    private companion object {
        /** The offers of a page. */
        const val PAGE = 200

        const val NONE = "none"

        /** The tabs of the offers by the scenario's words. */
        val SAID =
            mapOf(
                "all" to AuthorSaid.ALL,
                "offered" to AuthorSaid.OFFERED,
                "said different" to AuthorSaid.DIFFERENT,
                "said partly one" to AuthorSaid.PARTIAL,
            )
    }
}
