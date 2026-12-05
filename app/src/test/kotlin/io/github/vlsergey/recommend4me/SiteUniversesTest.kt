package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.DuplicateAnswer
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.Inclusion
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ItemRef
import io.github.vlsergey.recommend4me.api.model.LocalName
import io.github.vlsergey.recommend4me.api.model.SiteFandomBinding
import io.github.vlsergey.recommend4me.api.model.UniverseCharacters
import io.github.vlsergey.recommend4me.api.model.UniverseEntryBinding
import io.github.vlsergey.recommend4me.api.model.UniverseKeyRef
import io.github.vlsergey.recommend4me.api.model.UniverseName
import io.github.vlsergey.recommend4me.api.model.UniverseRef
import io.github.vlsergey.recommend4me.api.model.UniverseRelation
import io.github.vlsergey.recommend4me.api.model.UniverseRelationRequest
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.universe.SiteFandomRef
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.worklist.ListFacetValues
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListModelValues
import io.github.vlsergey.recommend4me.worklist.ListRows
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value

/**
 * The universes of the site's works: the site's fandoms universes of their own, bound by name, merged and taken out by
 * the user; an entry of the catalogue found by its button made a universe whose characters are read, the characters and
 * the pairings worked out within them, drafted from the site's tags through the dictionary.
 */
// More than a few seconds: in CI alone — the local build's tests take a minute at most together (user, 2026-11-18)
@Tag("ci")
class SiteUniversesTest : SiteTestBase() {
    /** A page of the universes the list gives, of a name holding [query], of the [values] alone. */
    private fun page(query: String? = null, values: List<String>? = null) =
        universes.listUniverses(query, values, null, null, null, null, 0, 500).body!!

    /** Every universe of the tests' data the list gives. */
    private fun listed() = page().universes

    companion object {
        /** The site of this class alone: its models of its own works. */
        const val SITE = "universesite"

        /** The universes like one asked at most. */
        const val SIMILAR = 10

        /** The pilots the user answered on: p9, of no answer, is the one the model's word is checked of. */
        const val ANSWERED = 9
    }

    override val site = SITE

    // What the bilinear suggester works out of the site's works: its facets learnt by it, a setting of the site's
    @BeforeEach fun bilinear() = learntBy(BILINEAR)

    @AfterEach fun cheapest() = learntBy(null)

    /** The universe of the entry U2 of the catalogue, as the test running made it: what its steps read. */
    @Autowired private lateinit var listIndexes: ListIndexes

    @Autowired private lateinit var duplicates: DuplicatesController

    /** The folder every fitting of a facet keeps its task in, as a bench reads it. */
    @Value("\${recommend4me.suggestion.tasks-folder}") private lateinit var tasksFolder: String

    private lateinit var u2: String

    @Test
    fun `an entry found by the button made a universe with its characters, and works are linked to it`() {
        capture("u1|Lone pilot|space|A pilot alone in orbit|")
        assertEquals(listOf("U1"), universeEntries.searchUniverses("Space").body!!.map { it.universe })
        val added = universes.addUniverse(UniverseRef("fake", "U1")).body!!
        val u1 = added.value
        assertEquals(listOf("fake:U1"), added.propertyEntries.map { it.value })
        assertEquals(true to 2, added.characters to added.characterCount)
        assertEquals(u1, universeEntries.searchUniverses("space").body!!.single().bound)
        // Added again, it is the same universe
        assertEquals(u1, universes.addUniverse(UniverseRef("fake", "U1")).body!!.value)
        assertEquals(
            listOf("Pilot", "The Pilot"),
            universeEntries.listCharacters("fake", "U1").body!!.single { it.character == "C1" }.names,
        )
        // The statements the site asked of the catalogue came with the characters, and are kept
        val pilot = stores.type("books")!!.universes.entries.characters("fake", "U1").single { it.id == "C1" }
        assertEquals(mapOf("P1" to listOf("Space Pilot")), pilot.properties)
        assertEquals(setOf("P1"), stores.type("books")!!.universes.findEntry("fake", "U1")!!.properties)

        // The station is said to be in the universe, but a place: shown, not kept as a character
        assertEquals(3, added.propertyEntries.single().total)
        val station = universeEntries.listCharacters("fake", "U1").body!!.single { it.character == "S1" }
        assertEquals(false, station.included)
        assertEquals(listOf("K2"), station.classes)
        val place = universeEntries.listUniverseClasses("fake", "U1").body!!.single { it.propertyClass == "K2" }
        assertEquals(Triple("place", false, 1), Triple(place.name, place.included, place.count))
        // The user keeps the places of the universe, then leaves this one out by itself, then takes both words back
        fun kept() = universes.getUniverse(u1).body!!.characterCount
        universeEntries.chooseUniverseClass("fake", "U1", "K2", Inclusion(true))
        assertEquals(3, kept())
        universeEntries.chooseUniverseEntry("fake", "U1", "S1", Inclusion(false))
        assertEquals(false, universeEntries.listCharacters("fake", "U1").body!!.single { it.character == "S1" }.choice)
        assertEquals(2, kept())
        universeEntries.resetUniverseEntry("fake", "U1", "S1")
        universeEntries.resetUniverseClass("fake", "U1", "K2")
        // The words stay over a refresh of the universe
        universeEntries.chooseUniverseEntry("fake", "U1", "S1", Inclusion(true))
        universes.addUniverse(UniverseRef("fake", "U1"))
        assertEquals(true, universeEntries.listCharacters("fake", "U1").body!!.single { it.character == "S1" }.included)
        universeEntries.resetUniverseEntry("fake", "U1", "S1")
        // Read again of its catalogue as the user presses for it, the universe as it is now; the universes like it by
        // their names' meaning, other than itself
        assertEquals(
            u1 to 2,
            universes.refreshUniverse(UniverseKeyRef(u1)).body!!.let { it.value to it.characterCount },
        )
        assertTrue(universes.listSimilarUniverses(u1, null, null, null, SIMILAR).body!!.none { it.value == u1 })

        // The universe is a value to pick for any work, linked to none yet; linked, it names itself by its entry
        assertTrue(searchController.listFacetValues(site, "universe", "space", 10).body!!.any { it.key == u1 })
        corrections.correctFacet(site, idOf(site, "u1"), FacetCorrection(facet = "universe", added = true, key = u1))
        fun universeOfWork() =
            items
                .getItem(site, idOf(site, "u1"))
                .body!!
                .allFacets
                .single { it.facet == "universe" }
                .propertyValues
                .find {
                    it.key == u1
                }
        assertEquals("Space opera", universeOfWork()?.name)

        // Its characters no more read: none kept is given to its works; read again, they are
        universes.chooseUniverseCharacters(UniverseCharacters(u1, false))
        assertEquals(false to 0, universes.getUniverse(u1).body!!.let { it.characters to it.characterCount })
        universes.chooseUniverseCharacters(UniverseCharacters(u1, true))
        assertEquals(2, kept())

        // Unbound from its entry, the entry goes with its characters; the universe and its works' links stay
        entryBindings.bindUniverseEntry(UniverseEntryBinding(u1, "fake", "U1", false, true))
        assertTrue(universes.getUniverse(u1).body!!.propertyEntries.isEmpty())
        assertTrue(universeEntries.listCharacters("fake", "U1").body!!.isEmpty())
        assertNotNull(universeOfWork())
    }

    @Test
    fun `the site's fandoms are universes of their own, bound by name, merged and taken out by the user`() {
        capture("h1|Wand|magic|A wand||x1|hp:Harry Potter")
        capture("h2|Broom|magic|A broom||x2|hp-movies:harry potter")
        capture("h3|Ring|magic|A ring||x3|lotr:The Lord of the Rings")
        capture("h5|Sword|magic|A sword||x5|lotr:The Lord of the Rings")
        fun universeOf(key: String) =
            stores.type("books")!!.universes.fandoms.sites.fandomOf(SiteFandomRef(site, key))!!.toString()
        // Two fandoms of one name, any case, are one universe; drafted to their works at once, named by the fandom
        val hp = universeOf("hp")
        val lotr = universeOf("lotr")
        assertEquals(hp, universeOf("hp-movies"))
        assertNotEquals(hp, lotr)
        assertEquals("Harry Potter", valueOf(idOf(site, "h1"), "universe", hp)?.draftedFrom)
        assertEquals("harry potter", valueOf(idOf(site, "h2"), "universe", hp)?.draftedFrom)
        assertEquals("Harry Potter", universes.getUniverse(hp).body!!.name)

        // The user's answer on one; merged into another, its fandoms and the answer are the other's
        corrections.correctFacet(site, idOf(site, "h3"), FacetCorrection(facet = "universe", added = true, key = lotr))
        universes.relateUniverses(UniverseRelationRequest(hp, lotr, UniverseRelation.MERGED))
        assertTrue(listed().none { it.value == lotr })
        assertEquals(hp, universeOf("lotr"))
        assertEquals(3, universes.getUniverse(hp).body!!.sites.size)
        // A work of the fandom merged no answer was on drafted of the dictionary as it is, never naming a universe
        // that is no more; its document of the list written anew by the change of the dictionary, no other work told
        assertEquals("The Lord of the Rings", valueOf(idOf(site, "h5"), "universe", hp)?.draftedFrom)
        assertNull(valueOf(idOf(site, "h5"), "universe", lotr))
        assertListed(idOf(site, "h5"), hp, lotr)
        assertTrue(
            stores.source(site)!!.corrections.facetsOf(idOf(site, "h3")).any {
                it.facet == "universe" && it.key == hp
            },
            "h3 ${stores.source(site)!!.corrections.facetsOf(idOf(site, "h3"))}",
        )

        // A site's fandom taken out is a universe of its own; put under another, its works are of the other too
        val ring = universes.bindSiteFandom(SiteFandomBinding(site, "lotr")).body!!.value
        assertNotEquals(hp, ring)
        namedAtOnce(ring, "The Lord of the Rings")
        universes.relateUniverses(UniverseRelationRequest(hp, ring, UniverseRelation.CHILD))
        assertEquals(listOf(hp), universes.getUniverse(ring).body!!.parents)
        assertNotNull(valueOf(idOf(site, "h3"), "universe", ring)?.draftedFrom)
        assertNotNull(valueOf(idOf(site, "h3"), "universe", hp))
        // A word on the two in place of the word before; one under a universe of its own descendants refused: a loop
        universes.relateUniverses(UniverseRelationRequest(ring, hp, UniverseRelation.CHILD))
        assertEquals(
            listOf(hp) to emptyList<String>(),
            universes.getUniverse(ring).body!!.let { it.children to it.parents },
        )
        // A site's fandom put down: a universe of its own under the one it leaves
        val ofHp = universes.bindSiteFandom(SiteFandomBinding(site, "hp-movies", under = true)).body!!.value
        assertEquals(listOf(hp), universes.getUniverse(ofHp).body!!.parents)
        val loop =
            assertFailsWith<Refused> {
                universes.relateUniverses(UniverseRelationRequest(ofHp, ring, UniverseRelation.CHILD))
            }
        assertEquals(Refusal.UNIVERSE_ABOVE, loop.refusal)
        universes.relateUniverses(UniverseRelationRequest(hp, ofHp, UniverseRelation.MERGED))
        assertEquals(hp, universeOf("hp-movies"))

        namedAndDescribed(hp)

        // An original work has no universe of its fandom
        capture("h4|Mine|magic|My own world||x4|originals:Originals")
        assertTrue(
            facetsOf(idOf(site, "h4"))
                .find { it.facet == "universe" }
                ?.propertyValues
                .orEmpty()
                .none { it.draftedFrom != null }
        )
    }

    /**
     * What the universe [hp] of the site's fandoms "hp" and "hp-movies" is shown by: a name of the user's over the
     * site's, and what the site says each fandom is of — none of a page that said nothing.
     */
    private fun namedAndDescribed(hp: String) {
        universes.nameUniverse(UniverseName(hp, "Мир ГП"))
        assertEquals("Мир ГП", universes.getUniverse(hp).body!!.name)
        universes.nameUniverse(UniverseName(hp, null))
        assertEquals("Harry Potter", universes.getUniverse(hp).body!!.name)

        stores
            .source(site)!!
            .items
            .describeFacetValues("fandom", mapOf("hp" to "By J. K. Rowling's books", "hp-movies" to ""))
        val said = universes.getUniverse(hp).body!!.sites.associate { it.key to it.description }
        assertEquals("By J. K. Rowling's books", said["hp"])
        assertNull(said["hp-movies"])
    }

    /**
     * The [universe] a site's fandom was taken out to is shown by the fandom's [name] at once — on its page and in the
     * list — not by its id till the queue names it (user, 2026-11-23).
     */
    private fun namedAtOnce(universe: String, name: String) {
        assertEquals(name, universes.getUniverse(universe).body!!.name)
        assertEquals(name, listed().single { it.value == universe }.name)
        // Found by a piece of its name, any case, and by its value alone: a page chosen in the database
        val found = page(query = name.drop(1).uppercase())
        assertTrue(found.universes.any { it.value == universe })
        val one = page(values = listOf(universe))
        assertEquals(listOf(universe) to 1, one.universes.map { it.value } to one.total)
    }

    @Test
    fun `the characters and the pairings of a work are worked out within its universes`() {
        u2 = universes.addUniverse(UniverseRef("fake", "U2")).body!!.value
        // Works of the universe, the site's line naming its pairing, and works of no universe
        repeat(12) { k ->
            capture("p$k|Pilots $k|space|Pilots fly starships in orbit near planets $k|Pilot/Captain")
            capture("q$k|Knights $k|dragons|A knight guards the princess in the castle $k|Knight/Princess")
        }
        repeat(12) { k ->
            corrections.correctFacet(
                site,
                idOf(site, "p$k"),
                FacetCorrection(facet = "universe", added = true, key = u2),
            )
        }
        // The user's word on most of them: of a few, how sure the model is of the rest hung on how the works fell into
        // its folds
        repeat(ANSWERED) { k ->
            listOf("fake:C1", "fake:C2").forEach {
                corrections.correctFacet(
                    site,
                    idOf(site, "p$k"),
                    FacetCorrection(facet = "characters", added = true, key = it),
                )
            }
            // No other: the model learns of the user's word alone, the other characters of the universe its noes
            corrections.completeFacet(site, idOf(site, "p$k"), "characters")
            corrections.correctFacet(
                site,
                idOf(site, "p$k"),
                FacetCorrection(facet = "pairings", added = true, key = "pair:fake:C1|fake:C2"),
            )
            // And of the pairings: the user's word alone, no pairing of an original character a chance of nothing
            corrections.completeFacet(site, idOf(site, "p$k"), "pairings")
        }
        // And of some works of no universe, said of none: no character — what the model learns of the knights' texts
        repeat(6) { k ->
            corrections.completeFacet(site, idOf(site, "q$k"), "universe")
            corrections.completeFacet(site, idOf(site, "q$k"), "characters")
        }
        // Two items of the site the user said are one work: held out of what is learnt together
        duplicates.answerDuplicate(
            "books",
            DuplicateAnswer(
                ItemRef(site, idOf(site, "p4")),
                ItemRef(site, idOf(site, "p5")),
                DuplicateAnswer.Verdict.SAME,
            ),
        )
        background.run()
        val store = stores.source(site)!!
        refresh(store)
        inBackground { suggestions.refresh(store) }
        // The pairings are made of the characters the model gave: once more, over what it gave
        inBackground { suggestions.refresh(store) }

        val facets = items.getItem(site, idOf(site, "p9")).body!!.allFacets
        charactersOfAWork(facets)
        CharactersTask.check(tasksFolder, store.id) { idOf(site, it) }
        noUniverseNoCharacters(facets)
        newWorkOffered(store)
        pairingQuoted(store)
        mainOrSecondary()
        originalCharactersAndPairs()
        universeOfFanFiction(store)
        noUniverseOfAnother(store)
        ownNames()
    }

    /** The characters and the pairing of a work of the universe ([facets] its facets), worked out by the model. */
    private fun charactersOfAWork(facets: List<ItemFacet>) {
        val characters = facets.single { it.facet == "characters" }.propertyValues
        assertEquals(
            setOf("fake:C1", "fake:C2"),
            characters.filter { it.inferred == true }.map { it.key }.toSet(),
            "characters $characters",
        )
        // Kept for the filters in the index of the list, filled after the models: the filter of the list runs no model
        background.run()
        assertEquals(
            setOf("fake:C1", "fake:C2"),
            listIndexes
                .of("books")
                .written { ListModelValues.of(it, site, listOf(idOf(site, "p9"))) }[idOf(site, "p9")]
                ?.get("characters")
                .orEmpty()
                .toSet(),
        )
        assertEquals("Pilot", characters.single { it.key == "fake:C1" }.name)
        val pairings = facets.single { it.facet == "pairings" }.propertyValues
        val pairing =
            assertNotNull(
                pairings.singleOrNull { it.offered != true },
                "the pairing given, of ${pairings.map { "${it.key} ${it.chance} offered ${it.offered}" }}",
            )
        assertEquals("pair:fake:C1|fake:C2", pairing.key)
        assertEquals("Pilot / Captain", pairing.name)
        // Beside the two it gives, no other character is guessed: no work was named with another (owner, 2026-12-01).
        // The other characters the work may have are offered by "…", with no chance
        val unanswered = characters.filter { it.corrected == null }
        assertEquals(0, unanswered.count { it.offered == true }, "characters $characters")
        val more = suggestionsApi.getCandidates(site, idOf(site, "p9"), "characters", null, null).body!!
        assertTrue(more.any { it.key == "oc:female" && it.chance == null }, "more $more")
    }

    /**
     * A universe the model gives a work lets it have the universe's characters; said to have no universe, a work has
     * none of one, its site's line shown above ([facets] the facets of a work of the universe).
     */
    private fun noUniverseNoCharacters(facets: List<ItemFacet>) {
        // A universe the model gives a work — more likely than not — lets it have the universe's characters, confirmed
        // or not
        fun outside() =
            items.getItem(site, idOf(site, "q9")).body!!.allFacets.filter {
                it.facet == "characters" || it.facet == "pairings"
            }
        val givenUniverse =
            items
                .getItem(site, idOf(site, "q9"))
                .body!!
                .allFacets
                .single { it.facet == "universe" }
                .propertyValues
                .any { it.key == u2 && it.inferred == true }
        if (givenUniverse) {
            val chosen =
                outside().single { it.facet == "characters" }.propertyValues.map { it.key } +
                    suggestionsApi.getCandidates(site, idOf(site, "q9"), "characters", null, null).body!!.map { it.key }
            assertTrue(chosen.any { it.startsWith("fake:C") }, "characters of q9 $chosen")
        }
        // Said to have no universe, a work has no characters of one: only its site's line, and the original characters
        // offered
        corrections.completeFacet(site, idOf(site, "q9"), "universe")
        val none = outside()
        assertTrue(
            none.all { f ->
                f.propertyValues.all { it.offered == true } &&
                    f.said.orEmpty().flatMap { it.words }.map { it.name } == listOf("Knight/Princess")
            },
            "outside $none",
        )
        // Its site's line is shown above
        assertEquals(
            listOf("Pilot/Captain"),
            facets.single { it.facet == "characters" }.said.orEmpty().flatMap { it.words }.map { it.name },
        )
    }

    /**
     * A new work of the universe: every character it may have offered, with how often its texts name them; "…" the
     * likeliest and the most named.
     */
    private fun newWorkOffered(store: SourceStore) {
        // A new work of the universe: every character it may have is offered, with how often its texts name them
        // A name of one word is a name written with a capital: the lower-case "captain" names nobody
        capture(
            "nc1|The captain|space|The Captain commands. The Captain waits. " +
                "The Captain sleeps, the captain of the guard does not|"
        )
        corrections.correctFacet(site, idOf(site, "nc1"), FacetCorrection(facet = "universe", added = true, key = u2))
        refresh(store)
        // The models fitted after the quiet — here at once; how often its texts name every character is counted for its
        // candidates alone
        inBackground { suggestions.refresh(store) }
        // The candidates wait for nothing: they offer what the weights say now, the work's kept chances
        // are made in the queue of the computations; a value the card gives is never offered beside it
        background.run()
        val offered = suggestionsApi.getCandidates(site, idOf(site, "nc1"), "characters", null, null).body!!
        val given =
            items
                .getItem(site, idOf(site, "nc1"))
                .body!!
                .allFacets
                .find { it.facet == "characters" }
                ?.propertyValues
                .orEmpty()
                .filter { it.offered != true }
                .map { it.key }
        assertEquals(
            setOf("fake:C1", "fake:C2", "oc:female", "oc:male"),
            (offered.map { it.key } + given).toSet(),
            "offered $offered, given $given",
        )
        assertTrue(offered.none { it.key in given }, "offered $offered, given $given")
        // The likeliest first; after them those the model has no chance of — the original characters, no work was named
        // with them — the most named first
        val chances = offered.map { it.chance }
        assertTrue(
            chances.dropWhile { it != null }.all { it == null } &&
                chances.filterNotNull().zipWithNext().all { (a, b) -> a >= b },
            "the likeliest first: $offered",
        )
        offered.find { it.key == "fake:C2" }?.let { assertEquals(3, it.mentions) }
        // Given or offered as the model's chance falls (above): when offered, no text of the work names it
        offered.find { it.key == "oc:male" }?.let { assertEquals(0, it.mentions) }
        assertEquals("Captain", offered.find { it.key == "fake:C2" }?.name ?: "Captain")
        // "…": the likeliest so many, then so many more of the rest the texts name three times at least, the most named
        // first, each once
        val more = suggestionsApi.getCandidates(site, idOf(site, "nc1"), "characters", 1, 2).body!!
        val byText =
            offered.drop(1).filter { (it.mentions ?: 0) >= 3 }.sortedByDescending { it.mentions }.take(2).map { it.key }
        assertEquals(offered.take(1).map { it.key } + byText, more.map { it.key }, "more $more of $offered")
        assertEquals(listOf(false) + byText.map { true }, more.map { it.named == true }, "more $more")
        // The passages naming a character, each by where it is: the annotation by the key of its label
        val quotes = suggestionsApi.getMentions(site, idOf(site, "nc1"), "characters", "fake:C2").body!!
        assertTrue(
            quotes.isNotEmpty() &&
                quotes.all { it.labelKey == "$site:text.annotation" && it.title == null && it.part == null },
            "quotes $quotes",
        )
        assertNotFound(Refusal.NO_FIELD) { suggestionsApi.getCandidates(site, idOf(site, "nc1"), "nope", null, null) }
    }

    /** The passages naming a pairing: those naming both its characters together, of a work the user said has both. */
    private fun pairingQuoted(store: SourceStore) {
        capture("nc2|Wingmen|space|The Pilot and the Captain fly together. The Captain lands alone.|")
        val nc2 = idOf(site, "nc2")
        corrections.correctFacet(site, nc2, FacetCorrection(facet = "universe", added = true, key = u2))
        listOf("fake:C1", "fake:C2").forEach {
            corrections.correctFacet(site, nc2, FacetCorrection(facet = "characters", added = true, key = it))
        }
        refresh(store)
        background.run()
        val together = suggestionsApi.getMentions(site, nc2, "pairings", "pair:fake:C1|fake:C2").body!!
        assertTrue(
            together.isNotEmpty() && together.all { it.labelKey == "$site:text.annotation" },
            "quotes of the pairing $together",
        )
    }

    /** The keys of the values of the work n1 of a [facet]. */
    private fun keysOf(facet: String) =
        items
            .getItem(site, idOf(site, "nc1"))
            .body!!
            .allFacets
            .find { it.facet == facet }
            ?.propertyValues
            .orEmpty()
            .map { it.key }

    /** The keys of the candidates of the work n1 of a [facet]. */
    private fun candidatesOf(facet: String) =
        suggestionsApi.getCandidates(site, idOf(site, "nc1"), facet, null, null).body!!.map { it.key }

    /** A character is a work's main one or its secondary one: never shown, given or offered in both. */
    private fun mainOrSecondary() {
        // A character is a work's main one or its secondary one: never shown, given or offered in both
        // No work has a secondary character yet: nothing to learn from, every character of the universe offered all the
        // same
        val untaught = suggestionsApi.getCandidates(site, idOf(site, "nc1"), "secondary-characters", null, null).body!!
        assertTrue(untaught.isNotEmpty() && untaught.all { it.chance == null }, "secondary $untaught")
        // Each with every name it goes by, the shown one first: a search finds it by any of them
        // — the pilot, unless the model gives it as a main one: a character is never offered in both
        val pilot = untaught.firstOrNull { it.key == "fake:C1" }
        if (pilot != null) assertEquals(listOf("Pilot", "The Pilot"), pilot.names)
        else assertTrue("fake:C1" in keysOf("characters"), "secondary $untaught, main ${keysOf("characters")}")
        corrections.correctFacet(
            site,
            idOf(site, "nc1"),
            FacetCorrection(facet = "characters", added = true, key = "fake:C1"),
        )
        assertTrue(
            "fake:C1" !in keysOf("secondary-characters") && "fake:C1" !in candidatesOf("secondary-characters"),
            "secondary ${keysOf("secondary-characters")}",
        )
        assertTrue(
            "fake:C2" in keysOf("secondary-characters") + candidatesOf("secondary-characters") ||
                "fake:C2" in keysOf("characters")
        )
        // Said secondary, it leaves the main ones — the model's word yields to the user's
        val secondary =
            corrections.correctFacet(
                site,
                idOf(site, "nc1"),
                FacetCorrection(facet = "secondary-characters", added = true, key = "fake:C2"),
            )
        assertTrue(
            "fake:C2" !in keysOf("characters") && "fake:C2" !in candidatesOf("characters"),
            "main ${keysOf("characters")}",
        )
        // The answer tells the page of both facets: the main ones show it no more
        val facets = secondary.body!!.facets.associateBy { it.facet }
        assertEquals(setOf("secondary-characters", "characters"), facets.keys)
        assertTrue("fake:C2" in facets.getValue("characters").hidden, "main ${facets["characters"]}")
        // Said main then, it is secondary no more: the earlier answer is taken back, not shown crossed out
        val main =
            corrections.correctFacet(
                site,
                idOf(site, "nc1"),
                FacetCorrection(facet = "characters", added = true, key = "fake:C2"),
            )
        assertTrue(
            "fake:C2" in keysOf("characters") && "fake:C2" !in keysOf("secondary-characters"),
            "main ${keysOf("characters")}, secondary ${keysOf("secondary-characters")}",
        )
        val after = main.body!!.facets.associateBy { it.facet }.getValue("secondary-characters")
        assertTrue(after.answers.none { it.key == "fake:C2" } && "fake:C2" in after.hidden, "secondary $after")
    }

    /** The original characters, many persons, main and secondary both; every pair of the main ones given or offered. */
    private fun originalCharactersAndPairs() {
        // The original characters are many persons: in both
        corrections.correctFacet(
            site,
            idOf(site, "nc1"),
            FacetCorrection(facet = "characters", added = true, key = "oc:female"),
        )
        assertTrue("oc:female" in keysOf("secondary-characters") + candidatesOf("secondary-characters"))
        // Shown by the key of its words; its name, which the model reads, stays one language
        val ofc =
            items
                .getItem(site, idOf(site, "nc1"))
                .body!!
                .allFacets
                .single { it.facet == "characters" }
                .propertyValues
                .single { it.key == "oc:female" }
        assertEquals("standard:character.oc-female", ofc.nameKey)
        assertEquals(UniverseFacet.ORIGINAL_CHARACTERS.getValue("oc:female"), ofc.name)
        // Every pair of the work's main characters is given or offered, a pair of characters added after the
        // fitting too: the model has no chance of it, offered all the same
        val had =
            items
                .getItem(site, idOf(site, "nc1"))
                .body!!
                .allFacets
                .single { it.facet == "characters" }
                .propertyValues
                .filter { it.offered != true && it.corrected != FacetValueInfo.Corrected.REMOVED }
                .map { it.key }
        val mains = (had + UniverseFacet.ORIGINAL_CHARACTERS.keys).distinct().sorted()
        val pairs = mains.flatMapIndexed { k, a -> mains.drop(k + 1).map { b -> UniverseFacet.pairing(a, b) } }.toSet()
        assertTrue("pair:fake:C2|oc:female" in pairs, "pairs $pairs")
        val pairingsShown = keysOf("pairings") + candidatesOf("pairings")
        assertTrue(pairingsShown.containsAll(pairs), "pairings $pairingsShown, pairs $pairs")
    }

    /**
     * The universe of a fan fiction worked out as its characters are; its universes all named, no other offered, till
     * taken back.
     */
    private fun universeOfFanFiction(store: SourceStore) {
        // The universe of a fan fiction is worked out as its characters are: given when likely, offered first when not
        capture("f1|Fleet tales|space|Ships of the fleet|")
        corrections.correctFacet(
            site,
            idOf(site, "f1"),
            FacetCorrection(facet = "kind", added = true, key = "fanfiction"),
        )
        refresh(store)
        inBackground { suggestions.refresh(store) }
        val universes =
            items
                .getItem(site, idOf(site, "f1"))
                .body!!
                .allFacets
                .single { it.facet == "universe" }
                .propertyValues
                .map { it.key }
        val offeredUniverses =
            suggestionsApi.getCandidates(site, idOf(site, "f1"), "universe", null, null).body!!.map {
                it.key
            }
        // Given when likely — beside U1, whose fandom "space" is f1's too —, else offered first
        assertTrue(
            u2 in universes || offeredUniverses.firstOrNull() == u2,
            "given $universes, offered $offeredUniverses",
        )

        // Its universes all named: no other is offered, the work has its own alone
        val u1 = this.universes.addUniverse(UniverseRef("fake", "U1")).body!!.value
        val unnamed = this.universes.addUniverse(UniverseRef("fake", "U3")).body!!.value
        // A universe a work was named with is among the values a work is scored by once the facet is fitted again,
        // after the quiet — here at once: the scoring kept is of the values it was fitted on
        capture("f2|Other fleet tales|space|Ships of another fleet|")
        corrections.correctFacet(site, idOf(site, "f2"), FacetCorrection(facet = "universe", added = true, key = u1))
        inBackground { suggestions.refresh(store) }
        fun universesOf(details: io.github.vlsergey.recommend4me.api.model.ItemDetails) =
            details.allFacets.single { it.facet == "universe" }.propertyValues.map { it.key } +
                suggestionsApi.getCandidates(site, idOf(site, "f1"), "universe", null, null).body!!.map { it.key }
        // The other universe: given by the model or offered among the candidates
        fun other(details: io.github.vlsergey.recommend4me.api.model.ItemDetails) = u1 in universesOf(details)
        // A universe of the dictionary no work was named with is never guessed: given nor offered
        assertTrue(unnamed !in universesOf(items.getItem(site, idOf(site, "f1")).body!!))
        // An answer is kept at once; the chances it changes are made as the work is read
        fun settled(item: Long) = items.getItem(site, item).body!!
        corrections.correctFacet(site, idOf(site, "f1"), FacetCorrection(facet = "universe", added = true, key = u2))
        assertTrue(other(settled(idOf(site, "f1"))))
        corrections.completeFacet(site, idOf(site, "f1"), "universe")
        val named = settled(idOf(site, "f1")).allFacets.single { it.facet == "universe" }
        assertEquals(true, named.complete)
        assertEquals(
            listOf(u2),
            named.propertyValues.filter { it.corrected != FacetValueInfo.Corrected.REMOVED }.map { it.key },
            "values ${named.propertyValues}",
        )
        assertEquals(
            emptyList(),
            suggestionsApi.getCandidates(site, idOf(site, "f1"), "universe", null, null).body!!.map {
                it.key
            },
        )
        // The list keeps it so too, whatever the model gave it before: its card and its filters
        val f1 = idOf(site, "f1")
        val listed = ListRows.facetsOf(store, listOf(f1), mapOf(f1 to mapOf("universe" to listOf(u1, u2))))
        assertEquals(listOf(u2), listed[UniverseFacet.KEY]?.get(f1))
        // Taken back, the others are offered again
        corrections.uncompleteFacet(site, idOf(site, "f1"), "universe")
        val reopened = settled(idOf(site, "f1"))
        assertNull(reopened.allFacets.single { it.facet == "universe" }.complete)
        assertTrue(other(reopened))
        entryBindings.bindUniverseEntry(UniverseEntryBinding(u1, "fake", "U1", false, true))
    }

    /** An original work, an alternative history and a realistic one have no universe of another's. */
    private fun noUniverseOfAnother(store: SourceStore) {
        // An original work, an alternative history and a realistic one have no universe of another's
        capture("o1|Our own world|space|Ships of the fleet|")
        corrections.correctFacet(
            site,
            idOf(site, "o1"),
            FacetCorrection(facet = "kind", added = true, key = "alternative-history"),
        )
        capture("o2|A school year|school|Lessons and friends|")
        corrections.correctFacet(site, idOf(site, "o2"), FacetCorrection(facet = "kind", added = true, key = "realism"))
        // A standard value is shown by its key
        val kind =
            items
                .getItem(site, idOf(site, "o1"))
                .body!!
                .allFacets
                .single { it.facet == "kind" }
                .propertyValues
                .single { it.key == "alternative-history" }
        assertEquals("standard:facet.kind.value.alternative-history", kind.nameKey)
        // Counted of the index of the list, written in the queue a second after the answer
        background.run()
        assertTrue(
            filtersController.listFilterValues("books", "kind", null, 0, 50, null).body!!.propertyValues.any {
                it.nameKey == "standard:facet.kind.value.realism"
            }
        )
        inBackground { suggestions.refresh(store) }
        assertEquals(
            emptyList(),
            suggestionsApi.getCandidates(site, idOf(site, "o1"), "universe", null, null).body!!.map {
                it.key
            },
        )
        assertEquals(
            emptyList(),
            suggestionsApi.getCandidates(site, idOf(site, "o2"), "universe", null, null).body!!.map {
                it.key
            },
        )
    }

    /** The user's own name of a character and of a universe over the catalogue's: shown everywhere in its place. */
    private fun ownNames() {
        // The user's own name of a character and of a universe over the catalogue's: shown everywhere in its place
        fun characterName() =
            items
                .getItem(site, idOf(site, "p9"))
                .body!!
                .allFacets
                .single { it.facet == "characters" }
                .propertyValues
                .single { it.key == "fake:C1" }
                .name
        this.universeEntries.nameUniverseEntry("fake", "C1", LocalName("Лётчица"))
        assertEquals("Лётчица", characterName())
        // Kept as the universe is read again from the catalogue, its characters made anew
        this.universes.addUniverse(UniverseRef("fake", "U2"))
        assertEquals("Лётчица", characterName())
        assertEquals(
            listOf("Лётчица", "Pilot"),
            this.universeEntries.listCharacters("fake", "U2").body!!.single { it.character == "C1" }.names.take(2),
        )
        this.universeEntries.nameUniverseEntry("fake", "U2", LocalName("Флот"))
        fun fleet() = listed().single { u -> u.propertyEntries.any { it.entry == "U2" } }
        assertEquals("Флот" to "Fleet", fleet().name to fleet().propertyEntries.single().catalogueName)
        // Taken back: the catalogue's names again
        this.universeEntries.nameUniverseEntry("fake", "C1", LocalName(null))
        this.universeEntries.nameUniverseEntry("fake", "U2", LocalName(""))
        assertEquals("Pilot", characterName())
        assertNull(fleet().propertyEntries.single().localName)
    }

    /**
     * The document of the work [id] in the index of the list, once the index is written of what changed, holds the
     * universe [has] and not [hasNot].
     */
    private fun assertListed(id: Long, has: String, hasNot: String) {
        inBackground { listIndexing.writeWaiting("books") }
        val key = ItemKey(site, id)
        val listed = ListFacetValues.of(listIndexes.of("books"), listOf(key))[key]?.get(UniverseFacet.KEY).orEmpty()
        assertTrue(has in listed && hasNot !in listed, "$id in the list: $listed")
    }
}
