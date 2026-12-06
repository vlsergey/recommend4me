package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.AuthorOfferRow
import io.github.vlsergey.recommend4me.api.model.AuthorPairRef
import io.github.vlsergey.recommend4me.api.model.AuthorPairRefs
import io.github.vlsergey.recommend4me.api.model.AuthorSaid
import io.github.vlsergey.recommend4me.author.AuthorOffersController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The offers of two authors of the sites to be one, as their page shows them: offered once their works are one and the
 * authors' duplicates are looked for — the pairs of their works shown, the rest apart, each author with their page on
 * the site, a work with its other authors —; found by the sites of their works; offered no more once told apart or
 * partly one, each word kept apart.
 */
class AuthorOfferSteps(private val stores: Stores, private val offerPages: AuthorOffersController) {
    private fun authorOf(source: String, key: String): Long =
        stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The rows of the offers of the type's authors of the word [said], as a page of them comes. */
    private fun offers(
        type: String,
        said: AuthorSaid,
        author: Long? = null,
        on: List<String>? = null,
        off: List<String>? = null,
    ) = offerPages.getAuthorOffers(type, said, author, on, off, 0, PAGE).body!!.offers

    private fun AuthorOfferRow.of(a: Long, b: Long) = setOf(first, second) == setOf(a, b)

    /** The card of the offer of the two authors, read after its row; none when they are not offered. */
    private fun card(a: Pair<String, String>, b: Pair<String, String>) =
        authorOf(a.second, a.first).let { first ->
            val second = authorOf(b.second, b.first)
            val type = stores.typeOf(a.second).id
            offers(type, AuthorSaid.OFFERED)
                .firstOrNull { it.of(first, second) }
                ?.let { row ->
                    offerPages
                        .readAuthorOfferCards(type, AuthorPairRefs(listOf(AuthorPairRef(row.first, row.second))))
                        .body!!
                        .single()
                }
        }

    @Then("the authors {string} of {string} and {string} of {string} are not offered")
    fun notOffered(a: String, aSource: String, b: String, bSource: String) =
        assertNull(card(a to aSource, b to bSource), "$a and $b offered")

    /** Offered by one pair of their works, the rest of the first author's works apart. */
    @Then(
        "the authors {string} of {string} and {string} of {string} are offered by the works {string} and {string}, " +
            "the rest of the first {string}"
    )
    fun offeredBy(a: String, aSource: String, b: String, bSource: String, aWork: String, bWork: String, rest: String) {
        val offer = card(a to aSource, b to bSource)!!
        assertEquals(1, offer.matching)
        assertEquals(
            listOf(idOf(aSource, aWork) to idOf(bSource, bWork)),
            offer.pairs.map { it.first.item to it.second.item },
        )
        assertEquals(rest.split(", ").map { idOf(aSource, it) }, offer.first.rest.map { it.item })
    }

    /** Asked for by the sites of their works of either author, refused of neither: in the database. */
    @Then(
        "the offer of the authors {string} of {string} and {string} of {string} is found by the sites {string} of " +
            "either, not by {string} of neither nor by {string} of either"
    )
    fun bySites(a: String, aSource: String, b: String, bSource: String, both: String, neither: String, none: String) {
        val first = authorOf(aSource, a)
        val second = authorOf(bSource, b)
        val type = stores.typeOf(aSource).id
        fun found(on: List<String>?, off: List<String>?) =
            offers(type, AuthorSaid.OFFERED, first, on, off).any { it.of(first, second) }
        assertTrue(found(both.split(", "), null), "the sites $both of either")
        assertFalse(found(null, listOf(neither)), "the site $neither of neither")
        assertFalse(found(listOf(none), null), "the site $none of either")
    }

    /** An author is shown with their page on the site, when it has one. */
    @Then(
        "in the offer of the authors {string} of {string} and {string} of {string} the second has the page {string}, " +
            "the first none"
    )
    fun pages(a: String, aSource: String, b: String, bSource: String, page: String) {
        val offer = card(a to aSource, b to bSource)!!
        assertEquals(page, offer.second.sites.single().url)
        assertNull(offer.first.sites.single().url)
    }

    /** A work of the pair with its other authors, each with their page; the other work of none. */
    @Then(
        "in the offer of the authors {string} of {string} and {string} of {string} the second's work is by " +
            "{string} too, of the page {string}, the first's by no other"
    )
    fun others(a: String, aSource: String, b: String, bSource: String, other: String, page: String) {
        val pair = card(a to aSource, b to bSource)!!.pairs.single()
        val written = pair.second.others.single()
        assertEquals(authorOf(bSource, other) to page, written.id to written.url)
        assertEquals(emptyList(), pair.first.others)
    }

    /** The pairs the user said a word on, kept apart: [word] "different" or "partly one". */
    @Then("the authors {string} of {string} and {string} of {string} are among those said {string}")
    fun saidSo(a: String, aSource: String, b: String, bSource: String, word: String) {
        val first = authorOf(aSource, a)
        val second = authorOf(bSource, b)
        val said = SAID.getValue(word)
        assertTrue(offers(stores.typeOf(aSource).id, said).any { it.of(first, second) }, "said $word")
        SAID.values
            .filter { it != said }
            .forEach { other ->
                assertFalse(offers(stores.typeOf(aSource).id, other).any { it.of(first, second) }, "said $other")
            }
    }

    /** Of the author's own pairs with the word: those said partly one marked so. */
    @Then("every pair of the author {string} of {string} is said partly one")
    fun partly(key: String, source: String) {
        val rows = offers(stores.typeOf(source).id, AuthorSaid.ALL, authorOf(source, key))
        assertTrue(rows.isNotEmpty() && rows.all { it.said == AuthorOfferRow.Said.PARTIAL }, "$rows")
    }

    @Then("no offer pairs the author {string} of {string} with itself")
    fun notItself(key: String, source: String) {
        val author = authorOf(source, key)
        assertTrue(
            offers(stores.typeOf(source).id, AuthorSaid.OFFERED).none { it.first == author && it.second == author }
        )
    }

    private companion object {
        /** A page holding every offer of the scenario. */
        const val PAGE = 50

        /** The words the user said kept apart, by the scenario's words. */
        val SAID = mapOf("different" to AuthorSaid.DIFFERENT, "partly one" to AuthorSaid.PARTIAL)
    }
}
