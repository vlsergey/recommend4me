package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorMergedBy
import io.github.vlsergey.recommend4me.api.model.SiteAuthorKey
import io.github.vlsergey.recommend4me.author.AuthorBinding
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * An author's page listing their page on another site as a place of theirs makes the two one author, marked as merged
 * by it — at once, a work of the other known or not — and never two the user told apart; a merge of the user's is
 * marked as theirs; a place given by the account's name is the account of the site's own key of that name, or one by
 * the name the search of the authors folds into the key once it is known.
 */
class AuthorPlaceSteps(
    private val stores: Stores,
    private val contexts: SourceContexts,
    private val authors: AuthorsController,
    private val binding: AuthorBinding,
) {
    /** The normalized author the site's author [key] is bound to; null of one the site keeps not. */
    private fun authorOf(source: String, key: String): Long? =
        stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key]

    /** The site's author [key] as the screen of its normalized author shows it. */
    private fun shown(source: String, key: String) =
        authors.getAuthor(stores.typeOf(source).id, authorOf(source, key)!!).body!!.sites.single {
            it.source == source && it.author == key
        }

    /** The places the author's page lists, by commas: none of an empty list. */
    @When("the page of the author {string} of {string} lists the places {string}")
    fun places(key: String, source: String, places: String) =
        contexts.of(source).authorPlaces(key, places.split(", ").filter { it.isNotEmpty() })

    @Then("the author {string} of {string} is the author {string} of {string}")
    fun same(key: String, source: String, other: String, otherSource: String) =
        assertEquals(authorOf(otherSource, other)!!, authorOf(source, key))

    @Then("the author {string} of {string} is not the author {string} of {string}")
    fun other(key: String, source: String, other: String, otherSource: String) =
        assertNotEquals(authorOf(otherSource, other), authorOf(source, key))

    @Then("the author {string} of {string} counts {int} work(s)")
    fun works(key: String, source: String, works: Int) = assertEquals(works, shown(source, key).works)

    @Then("the author {string} of {string} is merged by nothing")
    fun mergedByNothing(key: String, source: String) = assertNull(shown(source, key).mergedBy)

    /** The site's author merged by a place an author's page lists, the owner of the page told by its site and name. */
    @Then("the author {string} of {string} is merged by the place the page of {string} of {string} lists")
    fun mergedByPlace(key: String, source: String, name: String, ownerSource: String) {
        val merged = shown(source, key).mergedBy!!
        assertEquals(AuthorMergedBy.By.PLACE, merged.by)
        assertEquals(ownerSource to name, merged.owner!!.source to merged.owner!!.name)
    }

    @Then("the author {string} of {string} is merged by the user")
    fun mergedByUser(key: String, source: String) =
        assertEquals(AuthorMergedBy.By.USER, shown(source, key).mergedBy?.by)

    @When("the user takes the author {string} of {string} out of its author")
    fun takenOut(key: String, source: String) {
        authors.takeOutSiteAuthor(authorOf(source, key)!!, source, key)
    }

    @When("the user takes back the word on the authors {string} of {string} and {string} of {string}")
    fun wordTakenBack(a: String, aSource: String, b: String, bSource: String) {
        authors.answerAuthors(
            AuthorAnswer(SiteAuthorKey(aSource, a), SiteAuthorKey(bSource, b), AuthorAnswer.Verdict.NONE)
        )
    }

    /**
     * At the start the places of every author are read: one listed by two is named twice, not bound yet — it was bound
     * twice, the start failed on ficbook's (2026-11-16).
     */
    @When("the author {string} of {string} is bound twice at once")
    fun boundTwice(key: String, source: String) = binding.bind(stores.source(source)!!, listOf(key, key))

    @Then("the site {string} keeps the author {string}")
    fun kept(source: String, key: String) = assertTrue(authorOf(source, key) != null, "$source keeps $key")

    @Then("the site {string} keeps no author {string}")
    fun notKept(source: String, key: String) = assertNull(authorOf(source, key))
}
