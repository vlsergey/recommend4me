package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKinds
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/**
 * The answers on the tags and the universes kept before they were typed, as a file of the dictionaries holds them: a
 * row of a facet of tags or of the universes whose key is no number — a word, a site's own key — is no answer, skipped
 * by every reading of the answers (owner, 2026-12-10: "an attempt to read a non-number of the database as a tag's line
 * is simply ignored"; "the universes are numbers, normative"); the rows of the numbers and of the other facets read as
 * they are. No version of today writes such a row: it is the file's state, written by its SQL.
 */
class TagAnswerRowsTest {

    @TempDir lateinit var folder: Path

    @Test
    fun `a word kept as an answer on the tags or the universes is skipped, the numbers and other facets read`() {
        Database("dictionaries", folder.resolve("dictionaries"), "dictionaries").use { dictionaries ->
            val works = WorkRepository(dictionaries.dsl)
            val kinds =
                ValueKinds(
                    SourceSchema(
                        listOf(
                            FacetDef(TAGS, editable = true, examplesFrom = "site tags"),
                            FacetDef(GENRE),
                            FacetDef(UniverseFacets.UNIVERSE, editable = true),
                        )
                    )
                )
            val corrections = CorrectionRepository(dictionaries.dsl, SOURCE, works, kinds)
            val unknowns = UnknownRepository(dictionaries.dsl, SOURCE, works, kinds)
            val now = Instant.now()
            corrections.setNormative(ITEM, TAGS, ValueKey.Tag(TAG), true, now, null)
            corrections.setNormative(ITEM, UniverseFacets.UNIVERSE, ValueKey.Universe(UNIVERSE), true, now, null)
            corrections.setFacet(ITEM, GENRE, WORD, true, null, now, null)
            unknowns.say(ITEM, TAGS, "$TAG", now)
            val work = works.of(ItemKey(SOURCE, ITEM), now)
            dictionaries.dsl.connectionResult { c ->
                c.createStatement().use { s ->
                    s.execute(
                        "INSERT INTO work_facet_correction (work, facet, value_key, added, corrected_at) " +
                            "VALUES ($work, '$TAGS', '$WORD', TRUE, CURRENT_TIMESTAMP)"
                    )
                    s.execute(
                        "INSERT INTO work_facet_correction (work, facet, value_key, added, corrected_at) " +
                            "VALUES ($work, '${UniverseFacets.UNIVERSE}', '$WORD', TRUE, CURRENT_TIMESTAMP)"
                    )
                    s.execute("INSERT INTO work_facet_unknown VALUES ($work, '$TAGS', '$WORD', CURRENT_TIMESTAMP)")
                }
            }
            val universe = UniverseFacets.UNIVERSE to ValueKey.Universe(UNIVERSE)
            val expected = setOf(TAGS to ValueKey.Tag(TAG), GENRE to ValueKey.Word(WORD), universe)
            assertEquals(expected, corrections.facetsOf(ITEM).map { it.facet to it.key }.toSet())
            assertEquals(listOf(ValueKey.Tag(TAG)), corrections.onValues.ofFacet(TAGS).map { it.key })
            val asked = listOf(ValueKey.Word(WORD), ValueKey.Tag(TAG))
            assertEquals(listOf(ValueKey.Tag(TAG)), corrections.onValues.facetsWith(TAGS, asked).map { it.key })
            assertEquals(listOf("$TAG"), unknowns.ofFacet(TAGS).map { it.key })
            assertEquals(
                listOf(ValueKey.Universe(UNIVERSE)),
                corrections.onValues.ofFacet(UniverseFacets.UNIVERSE).map { it.key },
            )
            // Taken back by its number, the tag's answer goes; the word stays unread
            corrections.unsetNormative(ITEM, TAGS, ValueKey.Tag(TAG))
            val left = corrections.facetsOf(ITEM).map { it.facet to it.key }.toSet()
            assertEquals(setOf(GENRE to ValueKey.Word(WORD), universe), left)
        }
    }

    private companion object {
        const val SOURCE = "site"
        const val ITEM = 7L
        const val TAGS = "tags"
        const val GENRE = "genre"
        const val TAG = 42L
        const val UNIVERSE = 5L
        const val WORD = "хогвартс"
    }
}
