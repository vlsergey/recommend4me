package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.AuthorKind
import io.github.vlsergey.recommend4me.api.model.SiteAuthorKey
import io.github.vlsergey.recommend4me.author.AuthorRepository
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The authors of a type as their screen lists them — every author with works, the most works first, found by a name of
 * theirs; the merged with their sites' authors; an author with the rest of their works — and the user's words on two of
 * them: told apart as the application keeps it, refused of two who are one by now, or of an author no site keeps.
 */
class AuthorListSteps(private val stores: Stores, private val authors: AuthorsController) {
    private fun authorOf(source: String, key: String): Long =
        stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    private fun listed(type: String, kind: AuthorKind, name: String?, size: Int) =
        authors.listAuthors(type, kind, name, 0, size).body!!.authors

    /** The authors [after] (by commas, "<key> of <site>") listed after the [first]: of fewer works. */
    @Then("the authors of {string} list {string} of {string} before {string}")
    fun order(type: String, first: String, source: String, after: String) {
        val all = listed(type, AuthorKind.ALL, null, ALL).map { it.id }
        val later = after.split(", ").map { it.split(" of ").let { (key, site) -> authorOf(site, key) } }
        val own = all.filter { it == authorOf(source, first) || it in later }
        assertEquals(authorOf(source, first), own.first(), "authors $all")
        assertEquals(later.toSet(), own.drop(1).toSet(), "authors $all")
        assertEquals(all.first(), listed(type, AuthorKind.ALL, null, 1).single().id, "a page of one")
    }

    @Then("the authors of {string} named like {string} are {string} of {string} alone")
    fun named(type: String, name: String, key: String, source: String) =
        assertEquals(listOf(authorOf(source, key)), listed(type, AuthorKind.ALL, name, PAGE).map { it.id })

    @Then("the author {string} of {string} has the rest of its works {string}")
    fun rest(key: String, source: String, works: String) =
        assertEquals(
            works.split(", ").map { idOf(source, it) }.toSet(),
            authors.getAuthor(stores.typeOf(source).id, authorOf(source, key)).body!!.rest.map { it.item }.toSet(),
        )

    @Then("the authors {string} of {string} and {string} of {string} are told apart")
    fun apart(a: String, aSource: String, b: String, bSource: String) {
        val told = stores.typeOf(aSource).authors.distinct.told()
        assertEquals(false, told[AuthorRepository.pair(authorOf(aSource, a), authorOf(bSource, b))])
    }

    @Then("saying the authors {string} of {string} and {string} of {string} are different is refused: they are one")
    fun refusedOne(a: String, aSource: String, b: String, bSource: String) {
        val answer = AuthorAnswer(SiteAuthorKey(aSource, a), SiteAuthorKey(bSource, b), AuthorAnswer.Verdict.DIFFERENT)
        assertEquals(Refusal.AUTHORS_ONE, assertFailsWith<Refused> { authors.answerAuthors(answer) }.refusal)
    }

    @Then("saying the authors {string} of {string} and {string} of {string} are different is refused: no such author")
    fun refusedNone(a: String, aSource: String, b: String, bSource: String) {
        val answer = AuthorAnswer(SiteAuthorKey(aSource, a), SiteAuthorKey(bSource, b), AuthorAnswer.Verdict.DIFFERENT)
        assertNotFound(Refusal.NO_SUCH_AUTHOR) { authors.answerAuthors(answer) }
    }

    @Then("the merged authors of {string} list {string} of {string} of the site's authors {string}")
    fun merged(type: String, key: String, source: String, keys: String) {
        val author = listed(type, AuthorKind.MERGED, null, PAGE).single { it.id == authorOf(source, key) }
        assertEquals(keys.split(", ").toSet(), author.sites.map { it.author }.toSet())
    }

    private companion object {
        /** A page holding every author of the application of the tests. */
        const val ALL = 500
        const val PAGE = 50
    }
}
