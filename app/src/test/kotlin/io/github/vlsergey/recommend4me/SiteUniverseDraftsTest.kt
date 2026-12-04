package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.MarkAnswer
import io.github.vlsergey.recommend4me.api.model.MarkVerdict
import io.github.vlsergey.recommend4me.api.model.MarkingCardsRequest
import io.github.vlsergey.recommend4me.api.model.MarkingItem
import io.github.vlsergey.recommend4me.api.model.MarkingOrder
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.draft.LayerDrafting
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * Characters and a universe drafted from the site's tags by the dictionary — the entries of every universe the
 * dictionary has, made and taken away — and the user's word over them; the works of a pairing of the dictionary to mark
 * as the index of the list holds it, their cards read apart.
 */
class SiteUniverseDraftsTest : SiteTestBase() {

    /** The universe of the entry U2 of the catalogue, as the test running made it: what its steps read. */
    private lateinit var u2: String

    @Test
    fun `characters and universe drafted from the site's tags by the dictionary, the user's word over them`() {
        // The dictionary without the entry: nothing to draft from
        universes.listUniverses(null, null, null, null, null, null, 0, 500).body!!.universes.forEach { u ->
            u.propertyEntries.forEach {
                entryBindings.bindUniverseEntry(UniverseEntryBinding(u.value, it.catalogue, it.entry, false, true))
            }
        }
        capture("g1|Wingmen|space|Two friends fly a starship|Space Pilot & Captain")
        assertNull(valueOf(idOf(site, "g1"), "characters", "fake:C1"))

        // The universe added: its pilot is stated to be the site's "Space Pilot" — drafted a main character
        // of the work captured before, and of one captured now; the universe with it, the pilot's alone
        u2 = universes.addUniverse(UniverseRef("fake", "U2")).body!!.value
        // The works drafted of the dictionary as it is, as they are read: the work captured before and the one now
        capture("g2|Wingmen again|space|The friends fly once more|Space Pilot & Captain")
        listOf(idOf(site, "g1"), idOf(site, "g2")).forEach { id ->
            val pilot = assertNotNull(valueOf(id, "characters", "fake:C1"), "characters of $id: ${facetsOf(id)}")
            assertEquals("Space Pilot", pilot.draftedFrom)
            assertNull(pilot.inferred)
            assertEquals("Space Pilot", valueOf(id, "universe", u2)?.draftedFrom, "universe of $id")
        }
        // The captain has no tag of the site in the catalogue: not drafted
        assertNull(valueOf(idOf(site, "g1"), "characters", "fake:C2")?.draftedFrom)
        // Drafted of the layer, not of the site: made of the dictionary as the work is read, kept nowhere
        assertEquals(
            setOf(UniverseFacets.CHARACTERS to "fake:C1", UniverseFacets.UNIVERSE to u2),
            drafted(idOf(site, "g1")).getValue(idOf(site, "g1")).map { it.facet to it.key }.toSet(),
        )
        val pairing = pairingOfTheDictionary()
        pairingAnswered(pairing)
        pairingScored(pairing)
        everyOrder(pairing)
        draftsFollowThePage()
    }

    /** The works offered to mark by the [pairing] — those [answered] on, or not — in the [order] asked. */
    private fun toMark(pairing: String, answered: Boolean = false, order: MarkingOrder = MarkingOrder.SCORE) =
        marking.getMarkingWorks(UniverseFacets.PAIRINGS, pairing, answered, order, 0, 50).body!!.works

    /** The cards of the works [ids] of the site by the [pairing], read apart. */
    private fun cards(pairing: String, vararg ids: Long) =
        marking
            .readMarkingCards(
                MarkingCardsRequest(UniverseFacets.PAIRINGS, pairing, ids.map { MarkingItem("site", it) })
            )
            .body!!

    /**
     * A pairing of the dictionary's characters, by its key alone — none kept, no work of the index holding it: none
     * offered to mark by it; the cards of its works read by their keys. Its key.
     */
    private fun pairingOfTheDictionary(): String {
        val made = pairingsApi.getPairing(UniverseFacets.pairing("fake:C2", "fake:C1")).body!!
        assertEquals(UniverseFacets.pairing("fake:C1", "fake:C2"), made.key)
        assertEquals(setOf("Pilot", "Captain"), made.characters.map { it.name }.toSet())
        // The index of the list written of the works drafted, after the quiet: a universe of the pilot, no pairing
        background.run()
        assertTrue(toMark(made.key).none { it.item in setOf(idOf(site, "g1"), idOf(site, "g2")) })
        // The cards of the works asked by their keys, in the order asked: the line of the site, no word yet
        val read = cards(made.key, idOf(site, "g2"), idOf(site, "g1"))
        assertEquals(listOf(idOf(site, "g2"), idOf(site, "g1")), read.map { it.item })
        assertEquals(listOf("Space Pilot & Captain"), read.last().lines.map { it.line })
        assertTrue(read.all { it.answer == null })
        return made.key
    }

    /**
     * The user's three words on the works of the [pairing]: yes, the pairing the work's, its two characters its main
     * ones; not clear, nothing written, asked no more; no, answered so.
     */
    private fun pairingAnswered(pairing: String) {
        // Yes: the pairing the work's, its two characters its main ones; not clear: nothing written, asked no more
        fun counted() = pairingsApi.getPairing(pairing).body!!.let { Triple(it.yes, it.no, it.unknown) }
        val before = counted()
        marking.answerMarking(MarkAnswer("site", idOf(site, "g1"), UniverseFacets.PAIRINGS, pairing, MarkVerdict.YES))
        marking.answerMarking(
            MarkAnswer("site", idOf(site, "g2"), UniverseFacets.PAIRINGS, pairing, MarkVerdict.UNKNOWN)
        )
        val g1 =
            stores
                .source("site")!!
                .corrections
                .facetsOf(idOf(site, "g1"))
                .filter { it.added }
                .map { it.facet to it.key }
                .toSet()
        assertTrue(
            g1.containsAll(
                setOf(
                    UniverseFacets.PAIRINGS to pairing,
                    UniverseFacets.CHARACTERS to "fake:C1",
                    UniverseFacets.CHARACTERS to "fake:C2",
                )
            ),
            "g1: $g1",
        )
        assertTrue(
            stores.source("site")!!.corrections.facetsOf(idOf(site, "g2")).none { it.facet == UniverseFacets.PAIRINGS }
        )
        assertTrue(toMark(pairing).none { it.item in setOf(idOf(site, "g1"), idOf(site, "g2")) })
        assertEquals(
            mapOf(idOf(site, "g1") to MarkVerdict.YES, idOf(site, "g2") to MarkVerdict.UNKNOWN),
            toMark(pairing, answered = true)
                .filter { it.item in setOf(idOf(site, "g1"), idOf(site, "g2")) }
                .associate { it.item to it.answer },
        )
        assertEquals(Triple(before.first + 1, before.second, before.third + 1), counted())
        // A pairing the user answered on is listed among every pairing known, as one pairing is told
        assertEquals(
            pairingsApi.getPairing(pairing).body,
            pairingsApi.listPairings().body!!.single { it.key == pairing },
        )
        assertEquals(
            listOf(MarkVerdict.YES, MarkVerdict.UNKNOWN),
            cards(pairing, idOf(site, "g1"), idOf(site, "g2")).map { it.answer },
        )
        // No: answered so, the characters as they were
        marking.answerMarking(MarkAnswer("site", idOf(site, "g2"), UniverseFacets.PAIRINGS, pairing, MarkVerdict.NO))
        assertEquals(
            listOf(false),
            stores
                .source("site")!!
                .corrections
                .facetsOf(idOf(site, "g2"))
                .filter { it.facet == UniverseFacets.PAIRINGS }
                .map { it.added },
        )
        assertTrue(
            stores.source("site")!!.corrections.facetsOf(idOf(site, "g2")).none {
                it.facet == UniverseFacets.CHARACTERS
            }
        )
    }

    /** The model of the pairings learnt of the user's words: a card tells its chance of the [pairing] of each work. */
    private fun pairingScored(pairing: String) {
        refresh(stores.source("site")!!)
        background.run()
        val chances = cards(pairing, idOf(site, "g1"), idOf(site, "g2")).map { it.chance }
        assertTrue(chances.all { it != null && it in 0.0..1.0 }, "chances $chances")
    }

    /**
     * Every order of the works of the [pairing] shows the same works, each as it was answered on; taken back, the works
     * neither answered nor held by the index with the pairing once it is written again.
     */
    private fun everyOrder(pairing: String) {
        // Every order shows the same works, each as it was answered on
        MarkingOrder.entries.forEach { order ->
            assertEquals(
                toMark(pairing).map { it.item }.toSet(),
                toMark(pairing, order = order).map { it.item }.toSet(),
                "open, $order",
            )
            assertEquals(
                mapOf(idOf(site, "g1") to MarkVerdict.YES, idOf(site, "g2") to MarkVerdict.NO),
                toMark(pairing, true, order)
                    .filter { it.item in setOf(idOf(site, "g1"), idOf(site, "g2")) }
                    .associate { it.item to it.answer },
                "answered, $order",
            )
        }
        // Taken back: neither answered, nor to mark — the index holds the pairing of neither once written again
        listOf(idOf(site, "g1"), idOf(site, "g2")).forEach {
            marking.unanswerMarking("site", it, UniverseFacets.PAIRINGS, pairing)
        }
        listOf("fake:C1", "fake:C2").forEach {
            corrections.uncorrectFacet("site", idOf(site, "g1"), UniverseFacets.CHARACTERS, it)
        }
        background.run()
        val both = setOf(idOf(site, "g1"), idOf(site, "g2"))
        assertTrue(toMark(pairing).none { it.item in both } && toMark(pairing, true).none { it.item in both })
    }

    /**
     * The drafts follow the site's page; the user's word over them — a value taken away stays so, a yes is the user's;
     * the universe gone, its drafts go.
     */
    private fun draftsFollowThePage() {
        // The site's page changes: the drafts follow it — the pilot no more on the line, no more drafted
        capture("g3|Wingmen third|space|They fly a third time|Space Pilot & Captain")
        assertEquals("Space Pilot", valueOf(idOf(site, "g3"), "characters", "fake:C1")?.draftedFrom)
        capture("g3|Wingmen third|space|They fly a third time|Captain & Navigator")
        assertNull(valueOf(idOf(site, "g3"), "characters", "fake:C1")?.draftedFrom)
        assertTrue(drafted(idOf(site, "g3")).values.all { it.isEmpty() })

        // The user takes the pilot away: taken away it stays, whatever the dictionary does
        corrections.correctFacet(
            "site",
            idOf(site, "g1"),
            FacetCorrection(facet = "characters", added = false, key = "fake:C1"),
        )
        universes.addUniverse(UniverseRef("fake", "U2"))
        // The works of the universe added drafted again, in the background
        background.run()
        val removed = assertNotNull(valueOf(idOf(site, "g1"), "characters", "fake:C1"))
        assertEquals(FacetValueInfo.Corrected.REMOVED, removed.corrected)
        assertNull(removed.draftedFrom)

        // The user's yes is the user's word: shown as confirmed, no more a draft
        corrections.correctFacet(
            "site",
            idOf(site, "g2"),
            FacetCorrection(facet = "characters", added = true, key = "fake:C1"),
        )
        val confirmed = assertNotNull(valueOf(idOf(site, "g2"), "characters", "fake:C1"))
        assertEquals(FacetValueInfo.Corrected.CONFIRMED, confirmed.corrected)
        assertNull(confirmed.draftedFrom)

        // The entry gone, the drafts of it go too — what the model learnt of it is the model's to work out again
        entryBindings.bindUniverseEntry(UniverseEntryBinding(u2, "fake", "U2", false, true))
        assertNull(valueOf(idOf(site, "g2"), "universe", u2)?.draftedFrom)
        assertTrue(drafted(idOf(site, "g1"), idOf(site, "g2")).values.all { it.isEmpty() })
    }

    /** The drafts of the layer the works [ids] of the site are given now. */
    private fun drafted(vararg ids: Long) =
        stores.source("site")!!.let { s -> LayerDrafting.of(s, s.items.facetsOf(ids.toList())) }
}
