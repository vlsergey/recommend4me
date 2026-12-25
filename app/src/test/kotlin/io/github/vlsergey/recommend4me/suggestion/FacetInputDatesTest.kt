package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.draft.DictionaryDates
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.value.ValueKind
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** The dates in the two database files outlive a pass and are compared before reading a training set. */
class FacetInputDatesTest {
    @TempDir lateinit var folder: Path

    private val first = Instant.parse("2026-12-23T22:00:00Z")
    private val edit = first.plusSeconds(1)
    private val pass = edit.plusSeconds(1)
    private val later = pass.plusSeconds(1)
    private val fields = listOf("tags", "languages")

    @Test
    fun `a tag edit dates just the dictionary of its type and leaves the language model current`() {
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { db ->
            val dates = DictionaryDates(db.dsl)
            val model = FacetInputs("counting", first, null, null)
            dates.tagsChanged("books", edit)
            dates.tagsChanged("books", first)
            val books = dates.of("books")
            assertEquals(edit, books.changedAt(ValueKind.TAG))
            assertFalse(model.current("counting", null, books.changedAt(ValueKind.TAG), null))
            assertTrue(model.current("counting", null, books.changedAt(ValueKind.WORD), null))
            assertNull(books.changedAt(ValueKind.UNIVERSE))
            assertNull(books.changedAt(ValueKind.CHARACTER))
            assertNull(dates.of("games").changedAt(ValueKind.TAG))

            dates.universesChanged(pass)
            dates.charactersChanged(later)
            val changed = dates.of("books")
            assertEquals(pass, changed.changedAt(ValueKind.UNIVERSE))
            assertEquals(later, changed.changedAt(ValueKind.CHARACTER))
            assertEquals(later, changed.changedAt(ValueKind.PAIRING))
            assertEquals(edit, changed.changedAt(ValueKind.TAG))
            assertNull(changed.changedAt(ValueKind.WORD))
        }
    }

    @Test
    fun `a repeated walk leaves later fields current until its output changes, even across a restart`() {
        val file = folder.resolve("model")
        Database("model", file, "model").use { db ->
            val dates = FacetInputDates(db.dsl, "site")
            val models = SuggestionRepository(db.dsl, "site")
            fields.forEach { facet ->
                models.saveSuggester(
                    facet,
                    "counting",
                    first,
                    1L,
                    byteArrayOf(1),
                    listOf("1"),
                    null,
                    SuggesterFit(null, 1L, 1, 1),
                )
                dates.held(facet, first, changed = true)
            }
            dates.held("tags", edit, changed = false)
            val same = dates.of(fields)
            assertTrue(same.getValue("languages").current("counting", null, null, same.getValue("tags").outputAt))
            dates.held("tags", pass, changed = true)
        }
        Database("model", file, "model").use { db ->
            val dates = FacetInputDates(db.dsl, "site")
            val kept = dates.of(fields)
            val preceding = kept.getValue("tags").outputAt
            assertTrue(kept.getValue("tags").unreportedSince(edit))
            assertFalse(kept.getValue("tags").unreportedSince(pass))
            assertFalse(kept.getValue("languages").current("counting", null, null, preceding))
            dates.held("languages", pass, changed = false)
            assertTrue(dates.of(fields).getValue("languages").current("counting", null, null, preceding))
            dates.fittedAnew("tags", pass)
            assertFalse(dates.of(fields).getValue("tags").unreportedSince(edit))
        }
    }

    @Test
    fun `an answer arriving during a pass waits without moving the date of the shared works`() {
        Database("model", folder.resolve("model"), "model").use { db ->
            val changes = ModelAutoChanges(db.dsl)
            val key = ModelAutoChanges.fields("site")
            fun state() = changes.fieldChanges(listOf(key)).getValue(key)
            changes.changed(key, edit, works = true)
            changes.changed(key, later, works = false)
            changes.changed(key, first, works = true)
            changes.fitted(key, pass)
            val during = state()
            assertTrue(during.waiting)
            assertEquals(edit, during.worksAt)
            assertFalse(FacetInputs("counting", first, null, null).current("counting", during.worksAt, null, null))
            assertTrue(FacetInputs("counting", pass, null, null).current("counting", during.worksAt, null, null))
            assertFalse(FacetInputs("counting", pass, later, null).current("counting", during.worksAt, null, null))
            changes.fitted(key, later.plusSeconds(1))
            assertFalse(state().waiting)
        }
    }
}
