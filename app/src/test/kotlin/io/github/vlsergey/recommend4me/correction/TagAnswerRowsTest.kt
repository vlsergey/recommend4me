package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/**
 * The answers on the tags kept before they were typed, as a file of the dictionaries holds them: a row of a facet of
 * tags whose key is no tag's number — a word, a site's own key — is no answer, skipped by every reading of the answers
 * (owner, 2026-12-10: "an attempt to read a non-number of the database as a tag's line is simply ignored"); the rows of
 * the tags' numbers and of the other facets read as they are. No version of today writes such a row: it is the file's
 * state, written by its SQL.
 */
class TagAnswerRowsTest {

    @TempDir lateinit var folder: Path

    @Test
    fun `a word kept as an answer on the tags is skipped, the tags' numbers and other facets read`() {
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { dictionaries ->
            val works = WorkRepository(dictionaries.dsl)
            val tagFacets = setOf(TAGS)
            val corrections = CorrectionRepository(dictionaries.dsl, SOURCE, works, tagFacets)
            val unknowns = UnknownRepository(dictionaries.dsl, SOURCE, works, tagFacets)
            val now = Instant.now()
            corrections.setTag(ITEM, TAGS, TAG, true, now, null)
            corrections.setFacet(ITEM, GENRE, WORD, true, null, now, null)
            unknowns.say(ITEM, TAGS, "$TAG", now)
            val work = works.of(ItemKey(SOURCE, ITEM), now)
            dictionaries.dsl.connectionResult { c ->
                c.createStatement().use { s ->
                    s.execute(
                        "INSERT INTO work_facet_correction (work, facet, value_key, added, corrected_at) " +
                            "VALUES ($work, '$TAGS', '$WORD', TRUE, CURRENT_TIMESTAMP)"
                    )
                    s.execute("INSERT INTO work_facet_unknown VALUES ($work, '$TAGS', '$WORD', CURRENT_TIMESTAMP)")
                }
            }
            val expected = setOf(TAGS to "$TAG", GENRE to WORD)
            assertEquals(expected, corrections.facetsOf(ITEM).map { it.facet to it.key }.toSet())
            assertEquals(listOf("$TAG"), corrections.onValues.ofFacet(TAGS).map { it.key })
            assertEquals(listOf("$TAG"), corrections.onValues.facetsWith(TAGS, listOf(WORD, "$TAG")).map { it.key })
            assertEquals(listOf("$TAG"), unknowns.ofFacet(TAGS).map { it.key })
            // Taken back by its number, the tag's answer goes; the word stays unread
            corrections.unsetTag(ITEM, TAGS, TAG)
            assertEquals(setOf(GENRE to WORD), corrections.facetsOf(ITEM).map { it.facet to it.key }.toSet())
        }
    }

    private companion object {
        const val SOURCE = "site"
        const val ITEM = 7L
        const val TAGS = "tags"
        const val GENRE = "genre"
        const val TAG = 42L
        const val WORD = "хогвартс"
    }
}
