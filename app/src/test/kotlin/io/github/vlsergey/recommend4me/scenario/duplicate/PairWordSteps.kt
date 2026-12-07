package io.github.vlsergey.recommend4me.scenario.duplicate

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.DuplicatePair
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.WorkPairJournalEntry
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.springframework.http.HttpStatus

/**
 * The user's words on pairs of works, as the screen of the duplicates takes them and shows them: a work named "<work>
 * of <site>", a word one of SAME, DIFFERENT, TRANSLATION, PARTIAL (a part of the other), SERIES (of one series), or
 * "taken back"; said by the user, or by a model the user had mark the pairs. Every word is in the journal of the words,
 * the newest first, the newest alone to undo.
 */
class PairWordSteps(
    private val stores: Stores,
    private val duplicates: DuplicatesController,
    private val background: HeldBackground,
) {
    /** A work named "<work> of <site>". */
    private fun ref(named: String): ItemRef {
        val source = named.substringAfterLast(" of ")
        val work = named.substringBeforeLast(" of ")
        return ItemRef(source, stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work"))
    }

    /** Of every row — `| first | second | word | said by |` — the word said, everything that follows done. */
    @When("the user says of the pairs of works of {string}:")
    fun says(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            assertEquals(204, say(type, row).statusCode.value(), "$row")
            background.run()
        }

    /** Of every row — `| first | second | word | refusal |` — the word refused, by the key of the refusal's words. */
    @Then("saying of the pairs of works of {string} is refused:")
    fun refused(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val refused = assertFailsWith<Refused>("$row") { say(type, row) }
            assertEquals(row["refusal"], told(refused), "$row")
        }

    private fun say(type: String, row: Map<String?, String?>) =
        ref(row["first"]!!).let { a ->
            val b = ref(row["second"]!!)
            when (val word = row["word"]) {
                TAKEN_BACK -> duplicates.unanswerDuplicate(type, a.source, a.item, b.source, b.item)
                else -> {
                    val saidBy = row["said by"]?.takeIf { it.isNotEmpty() && it != THE_USER }
                    val verdict = DuplicateAnswer.Verdict.valueOf(word ?: error("no word: $row"))
                    duplicates.answerDuplicate(type, DuplicateAnswer(a, b, verdict, saidBy = saidBy))
                }
            }
        }

    @When("the user says the work {string} of {string} and the work {string} of {string} of {string} are one work")
    fun oneWork(a: String, aSource: String, b: String, bSource: String, type: String) {
        val answer = DuplicateAnswer(ref("$a of $aSource"), ref("$b of $bSource"), DuplicateAnswer.Verdict.SAME)
        assertEquals(204, duplicates.answerDuplicate(type, answer).statusCode.value())
        background.run()
    }

    /**
     * Of every row — `| first | second | word | same author |` — the pair as its window shows it, asked either way
     * round: the word on it ("none" of none; "<word> by the series" of one not said of the pair, its works held in one
     * series), whether the two are of one author.
     */
    @Then("the pairs of works of {string} show:")
    fun show(type: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val (a, b) = ref(row["first"]!!) to ref(row["second"]!!)
            val pair = duplicates.getDuplicatePair(type, b.source, b.item, a.source, a.item).body!!
            val shown = mapOf("word" to wordOf(pair), "same author" to if (pair.sameAuthor) "yes" else "no")
            row.filterKeys { it != "first" && it != "second" }
                .forEach { (k, v) ->
                    assertEquals(v, shown[k] ?: error("no column $k of a pair: $shown"), "$k of $row")
                }
        }

    private fun wordOf(pair: DuplicatePair) =
        (pair.answer?.name ?: NONE) + if (pair.derived == true) " by the series" else ""

    /**
     * The newest words of the journal on the two works, either way round, the newest first, a row a word: its "word"
     * and the word "before" it ("none" of none), who it is "said by" ("the user", a model's name, "the site's series"
     * of a word taken back as a series of a site came to hold the two), whether it is "to undo", whether it was said
     * "at once with the next" (the one below), the "titles" of its works.
     */
    @Then("the journal of {string} shows of the works {string} and {string}:")
    fun journal(type: String, a: String, b: String, rows: DataTable) {
        val words = wordsOn(type, ref(a), ref(b))
        val expected = rows.asMaps()
        assertTrue(words.size >= expected.size, "${expected.size} words of ${words.size}")
        expected.forEachIndexed { k, row ->
            val shown = facts(words, k)
            row.forEach { (c, v) ->
                assertEquals(v, shown[c] ?: error("no column $c of the journal: $shown"), "$c, $k")
            }
        }
    }

    private fun facts(words: List<WorkPairJournalEntry>, k: Int): Map<String, String> {
        val w = words[k]
        return mapOf(
            "word" to (w.answer?.name ?: NONE),
            "before" to (w.before?.name ?: NONE),
            "said by" to if (w.ofSeries) "the site's series" else w.saidBy ?: THE_USER,
            "to undo" to if (w.undoable) "yes" else "no",
            "at once with the next" to if (words.getOrNull(k + 1)?.saidAt == w.saidAt) "yes" else "no",
            "titles" to "${w.first.title} and ${w.second.title}",
        )
    }

    /** The newest word undone: a word of the journal itself, giving the pair the word before. */
    @When("the user undoes the newest word of the journal of {string} on the works {string} and {string}")
    fun undoes(type: String, a: String, b: String) {
        duplicates.undoDuplicateWord(type, wordsOn(type, ref(a), ref(b)).first().id)
    }

    @Then("undoing the oldest word of the journal of {string} on the works {string} and {string} is refused")
    fun oldestRefused(type: String, a: String, b: String) {
        val oldest = wordsOn(type, ref(a), ref(b)).last().id
        assertFailsWith<Refused> { duplicates.undoDuplicateWord(type, oldest) }
    }

    /** The words of the journal of the [type] on the two works, either way round, the newest first. */
    private fun wordsOn(type: String, a: ItemRef, b: ItemRef): List<WorkPairJournalEntry> {
        val pair = setOf(a, b)
        return duplicates.getDuplicateJournal(type, 0, JOURNAL).body!!.words.filter {
            setOf(ItemRef(it.first.source, it.first.item), ItemRef(it.second.source, it.second.item)) == pair
        }
    }

    companion object {
        /** The word taking back the word on a pair. */
        const val TAKEN_BACK = "taken back"

        /** Who said a word not said by a model. */
        const val THE_USER = "the user"

        private const val NONE = "none"

        /** The words of the journal read: the scenario's own are among the newest. */
        private const val JOURNAL = 200

        /** A refusal as a scenario names it: the key of its words, and ", not found" of what is not there. */
        fun told(refused: Refused): String =
            refused.refusal.code + if (refused.status == HttpStatus.NOT_FOUND) ", not found" else ""
    }
}
