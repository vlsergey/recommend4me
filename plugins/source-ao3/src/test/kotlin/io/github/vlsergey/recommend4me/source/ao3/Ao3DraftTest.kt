package io.github.vlsergey.recommend4me.source.ao3

import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.universe.CatalogueLookup
import io.github.vlsergey.recommend4me.universe.CharacterDraft
import io.github.vlsergey.recommend4me.universe.PairingDraft
import io.github.vlsergey.recommend4me.universe.UniverseDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import org.springframework.web.client.RestClient

class Ao3DraftTest {

    /**
     * A dictionary stating the tags of Archive of Our Own of two characters, one universe, and one tag of two
     * characters.
     */
    private val lookup =
        object : CatalogueLookup {
            private val characters =
                mapOf(
                    "hermione granger" to setOf(HERMIONE),
                    "harry potter" to setOf(HARRY),
                    "twins" to setOf(11L, 12L),
                )

            override fun universes(catalogue: String, property: String, value: String) =
                if (
                    catalogue == "wikidata" &&
                        property == "P8419" &&
                        value.lowercase() == "harry potter - j. k. rowling"
                )
                    setOf(HARRY_POTTER)
                else emptySet()

            override fun characters(catalogue: String, property: String, value: String) =
                if (catalogue == "wikidata" && property == "P8419") characters[value.lowercase()].orEmpty()
                else emptySet()
        }

    private val ao3 = Ao3(RestClient.create())

    @Test
    fun `the tags of a work draft its universe, its main characters and the pairing of a romantic relationship`() {
        val drafts =
            ao3.draft(
                mapOf(
                    Ao3.FANDOM to
                        listOf(
                            FacetValue("Harry Potter - J. K. Rowling", "Harry Potter - J. K. Rowling"),
                            FacetValue("Unknown Fandom", "Unknown Fandom"),
                        ),
                    Ao3.PAIRING to
                        listOf(
                            FacetValue("harry potter/hermione granger", "Hermione Granger/Harry Potter"),
                            FacetValue("harry potter & ron weasley", "Harry Potter & Ron Weasley"),
                            FacetValue("twins", "Twins"),
                        ),
                ),
                lookup,
            )
        assertEquals(
            setOf(
                UniverseDraft(HARRY_POTTER, "Harry Potter - J. K. Rowling"),
                CharacterDraft(HERMIONE, "Hermione Granger/Harry Potter"),
                CharacterDraft(HARRY, "Hermione Granger/Harry Potter"),
                PairingDraft(HERMIONE, HARRY, "Hermione Granger/Harry Potter"),
                CharacterDraft(HARRY, "Harry Potter & Ron Weasley"),
            ),
            // A platonic relationship drafts its characters alone, not a pairing, each kept for every
            // word that gave it; a tag two characters state is no draft at all
            drafts.toSet(),
        )
    }

    private companion object {
        /** The normalized characters the dictionary binds the two tags to. */
        const val HERMIONE = 17L
        const val HARRY = 19L

        /** The normalized fandom of the universe of Harry Potter. */
        const val HARRY_POTTER = 7L
    }
}
