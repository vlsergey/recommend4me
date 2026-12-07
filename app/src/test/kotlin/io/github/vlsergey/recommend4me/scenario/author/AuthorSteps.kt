package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorAnswer
import io.github.vlsergey.recommend4me.api.model.SiteAuthorKey
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.duplicate.PairWordSteps
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * The user's words on two authors of the sites, each named "<key> of <site>": SAME (one person), DIFFERENT, PARTIAL
 * (partly one), or "taken back" — said by the user, or by a model the user had mark them.
 */
class AuthorSteps(private val authors: AuthorsController, private val background: HeldBackground) {
    private fun keyOf(named: String) =
        SiteAuthorKey(named.substringAfterLast(" of "), named.substringBeforeLast(" of "))

    private fun answerOf(row: Map<String?, String?>): AuthorAnswer {
        val word = row["word"] ?: error("no word: $row")
        val verdict =
            if (word == PairWordSteps.TAKEN_BACK) AuthorAnswer.Verdict.NONE else AuthorAnswer.Verdict.valueOf(word)
        val saidBy = row["said by"]?.takeIf { it.isNotEmpty() && it != PairWordSteps.THE_USER }
        return AuthorAnswer(keyOf(row["first"]!!), keyOf(row["second"]!!), verdict, saidBy)
    }

    /**
     * Of every row — `| first | second | word | said by |` — the word said; everything that follows a word done, a word
     * taken back alone not waited for.
     */
    @When("the user says of the pairs of authors:")
    fun says(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val answer = answerOf(row)
            assertEquals(204, authors.answerAuthors(answer).statusCode.value(), "$row")
            if (answer.verdict != AuthorAnswer.Verdict.NONE) background.run()
        }

    /** Of every row — `| first | second | word | refusal |` — the word refused, by the key of the refusal's words. */
    @Then("saying of the pairs of authors is refused:")
    fun refused(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val refused = assertFailsWith<Refused>("$row") { authors.answerAuthors(answerOf(row)) }
            assertEquals(row["refusal"], PairWordSteps.told(refused), "$row")
        }

    companion object {
        /**
         * The content type of the scenarios of the authors' pairs and its two sites, naming the works' authors
         * ([io.github.vlsergey.recommend4me.SitePlugins]): their model learns of their words alone.
         */
        const val TYPE = "penned"
        const val SITE_A = "penneda"
        const val SITE_B = "pennedb"
    }
}
