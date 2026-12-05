package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.api.model.CardsRequest
import io.github.vlsergey.recommend4me.api.model.CatalogueEntryRef
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.FacetRole as ApiFacetRole
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.PageItem
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.api.model.ScorerQuality
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus

/**
 * The site as the application's interface: the extension's view of a work's page and of a list, the suggested tags
 * confirmed and rejected, a value added by its name, the works found for a link, a work's chances still to come. Every
 * test of it over the same [catalogue], each making it.
 */
// More than a few seconds: in CI alone — the local build's tests take a minute at most together (user, 2026-11-18)
@Tag("ci")
class SiteTest : SiteTestBase() {
    companion object {
        /** The site of this class alone: its models of its own works. */
        const val SITE = "tagsite"
    }

    override val site = SITE

    // What the bilinear suggester works out of the site's works: its facets learnt by it, a setting of the site's
    @BeforeEach fun bilinear() = learntBy(BILINEAR)

    @AfterEach fun cheapest() = learntBy(null)

    @Test
    fun `a work's page and a list show what the application knows, and the work's tags are corrected on them`() {
        catalogue()

        val page = pages.getPage("https://$site.example/work/x1?from=list").body!!
        assertEquals(site, page.source)
        assertEquals(idOf(site, "x1"), page.itemId)
        assertEquals(".tags", page.decor.facets.single().after)
        val item = assertNotNull(page.item)
        // A facet the work has no values of comes too, by the key of its label: the page adds values
        // to it. The application's layer is labelled in the standard namespace, the site's own in its own
        assertEquals("standard:facet.universe", item.facets.single { it.facet == "universe" }.labelKey)
        assertEquals("$site:facet.pairing", item.facets.single { it.facet == "pairing" }.labelKey)
        assertEquals("standard:facet.tags", item.facets.single { it.facet == "tags" }.labelKey)
        tagsOfItsKind(item)
        siteTagsShown()
        tagsCorrected()
        tagsAddedByName()
        predictionExplained()
        scorersCompared()
        answeredBeforeTraining()
        series()
        cardsAndLookups()
    }

    /** The work's tags worked out from the site's: the untagged work [item] given those of its kind, others offered. */
    private fun tagsOfItsKind(item: PageItem) {
        // The work's tags are worked out from the site's: of the untagged work the likeliest is of its kind — given,
        // or offered first: how far its chance reaches is the model's of the works of the type, the other classes'
        // too, in the one application of the tests
        val given = item.facets.single { it.facet == "tags" }.propertyValues
        val likeliest = given.filter { it.corrected == null }.maxByOrNull { it.chance ?: 0.0 }
        // Of its kind's two: which of them the first, of the dictionary of the tags of every class of the tests, all of
        // them noes of the works the user said all named, is the model's
        assertTrue(likeliest?.key in setOf(tag("space"), tag("ships")), "given $given")
        assertTrue(given.none { it.key == tag("dragons") && it.offered != true }, "given $given")
        // Beside what it is given, the likeliest others are offered: three the site does not give, at least
        assertTrue(given.count { it.corrected == null } >= 3, "given $given")
        // Asked for more: every other value of the facet, the likeliest first — the offered ones
        // among them, beyond them those whose chances are not kept
        val more = suggestionsApi.getCandidates(site, idOf(site, "x1"), "tags", null, null).body!!
        val offeredKeys = given.filter { it.offered == true }.map { it.key }.toSet()
        assertTrue(
            more.map { it.key }.containsAll(offeredKeys) && more.size > offeredKeys.size,
            "more $more, offered $offeredKeys",
        )
        assertTrue(
            more.none { c -> given.any { it.key == c.key && it.offered != true } },
            "none the work is given: $more",
        )
        // The values suggested for the work, of the facets of its source, each named and of a chance
        val suggested = suggestionsApi.getSuggestions(site, idOf(site, "x1")).body!!
        val facets = stores.source(site)!!.schema.facets.map { it.key }.toSet()
        assertTrue(suggested.all { it.facet in facets }, "suggested $suggested")
        assertTrue(
            suggested.flatMap { it.suggested }.all { it.name.isNotEmpty() && it.chance in 0.0..1.0 },
            "$suggested",
        )
        assertTrue(more.zipWithNext().all { (a, b) -> a.chance!! >= b.chance!! }, "the likeliest first: $more")
    }

    /** The site's tags its word, shown as they are; of the work's, the site's mistaken one the least likely. */
    private fun siteTagsShown() {
        // The site's tags are its word, shown as they are; of the work's, the site's mistaken one is the least likely
        val w1 = items.getItem(site, idOf(site, "w1")).body!!.allFacets
        assertEquals(
            setOf("space", "ships", "magic"),
            w1.single { it.facet == "tag" }.propertyValues.map { it.key }.toSet(),
        )
        assertEquals(false, w1.single { it.facet == "tag" }.editable)
        val worked = w1.single { it.facet == "tags" }
        assertEquals(true, worked.editable)
        // A value not given at all is less likely than not
        fun chanceOf(key: String) = worked.propertyValues.find { it.key == key }?.chance ?: 0.0
        // Of its kind's tags, the one the user gives every work of the kind likely; the other — of two of three — less
        assertTrue(chanceOf(tag("space")) > 0.5, "the work's tags ${worked.propertyValues}")
        assertTrue(
            chanceOf(tag("magic")) < chanceOf(tag("space")) && chanceOf(tag("magic")) < chanceOf(tag("ships")),
            "magic on a space work: ${worked.propertyValues}",
        )
        // The site's tag is shown all the same, unlikely as it is: given, or offered to answer on — never hidden
        val magic = worked.propertyValues.find { it.key == tag("magic") }
        assertNotNull(magic, "the site's magic of w1: ${worked.propertyValues}")
        // By its name — any case until the names are worked out again — with its chance
        assertEquals("magic", magic.name.lowercase())
        assertNotNull(magic.chance, "the chance of magic of w1: $magic")
        siteTagsMarked(worked)
    }

    /** The site's tags of the work's tags [worked] marked as the site's, before the model's own offers. */
    private fun siteTagsMarked(worked: ItemFacet) {
        // Marked as the site's, told apart from the model's offers; the model's own come after every one of the site's
        assertTrue(
            listOf("space", "ships", "magic").all { k ->
                worked.propertyValues.single { it.key == tag(k) }.fromSite == true
            },
            "${worked.propertyValues}",
        )
        assertTrue(
            worked.propertyValues.none {
                it.fromSite == true && it.key !in setOf(tag("space"), tag("ships"), tag("magic"))
            },
            "${worked.propertyValues}",
        )
        val siteAt = worked.propertyValues.indexOfLast { it.fromSite == true }
        assertTrue(
            worked.propertyValues.withIndex().none { (i, v) -> v.offered == true && v.fromSite != true && i < siteAt },
            "${worked.propertyValues}",
        )
    }

    /**
     * The site's word not corrected; the work's tags are: a value given and confirmed the user's, one taken away shown
     * so.
     */
    private fun tagsCorrected() {
        // The site's word is not corrected
        val refused =
            assertThrows<Refused> {
                corrections.correctFacet(
                    site,
                    idOf(site, "x1"),
                    FacetCorrection(facet = "tag", added = true, key = "space"),
                )
            }
        assertEquals(Refusal.SITE_FIELD, refused.refusal)
        // The field by the key of its label: the site's tags are a standard facet
        assertEquals(mapOf("field" to "standard:facet.tag"), refused.params)

        // The work's tags are: a value given and confirmed is the user's, one taken away is shown so
        corrections.correctFacet(
            site,
            idOf(site, "x1"),
            FacetCorrection(facet = "tags", added = true, key = tag("space")),
        )
        corrections.correctFacet(
            site,
            idOf(site, "x1"),
            FacetCorrection(facet = "tags", added = false, key = tag("ships")),
        )
        val facets =
            pages
                .getPage("https://$site.example/work/x1")
                .body!!
                .item!!
                .facets
                .single { it.facet == "tags" }
                .propertyValues
        // Confirmed where the model gave it, added where it only offered it: which, the model of the works of the
        // type says — of the other classes' too, in the one application of the tests
        val space = facets.single { it.key == tag("space") }.corrected
        assertTrue(space in setOf(FacetValueInfo.Corrected.CONFIRMED, FacetValueInfo.Corrected.ADDED), "space: $space")
        // A value taken away is still shown, crossed out, with the model's chance to keep its place by
        val ships = facets.single { it.key == tag("ships") }
        assertEquals(FacetValueInfo.Corrected.REMOVED, ships.corrected, "ships taken away: $facets")
        assertTrue(ships.chance != null, "ships keeps its chance: $ships")
    }

    /**
     * A tag added by its name finds the tag of that name; a new one is a new tag; one of a catalogue's entry is made of
     * the entry.
     */
    private fun tagsAddedByName() {
        // A tag added by its name finds a tag of that name, any case — the other classes' sites have theirs too, in the
        // one application of the tests; a new one is a new normalized tag of that name
        val before = wholly { stores.type("books")!!.tags.ids(it) }
        corrections.correctFacet(site, idOf(site, "x1"), FacetCorrection(facet = "tags", added = true, name = "MAGIC"))
        assertEquals(before, wholly { stores.type("books")!!.tags.ids(it) })
        corrections.correctFacet(site, idOf(site, "x1"), FacetCorrection(facet = "tags", added = true, name = "Космос"))
        val values = items.getItem(site, idOf(site, "x1")).body!!.allFacets.single { it.facet == "tags" }.propertyValues
        // Added — or confirmed, where the model gave it too
        val answeredYes = setOf(FacetValueInfo.Corrected.ADDED, FacetValueInfo.Corrected.CONFIRMED)
        val space = values.single { it.name == "Космос" }.key
        val yes = values.filter { it.corrected in answeredYes }
        val magic = yes.single { it.name.equals("magic", ignoreCase = true) }.key
        assertEquals(setOf(tag("space"), magic, space), yes.map { it.key }.toSet())
        // Found by its name first; the others it lacks to make the number, by the meaning of theirs, each once
        val found = searchController.listFacetValues(site, "tags", "mag", 10).body!!
        assertTrue(found.first().name.equals("magic", ignoreCase = true), "found $found")
        val mag = found.map { it.key }
        assertEquals(mag.distinct(), mag)
        // No tag goes by the name typed: the entries of the catalogue after the tags, each a new tag;
        // given, the tag is made of the entry, named by its label, bound to it
        val vessel = searchController.listFacetValues(site, "tags", "vessel", 10).body!!.single { it.entry != null }
        assertEquals("fake" to "E2", vessel.entry!!.catalogue to vessel.entry!!.entry)
        val made =
            corrections
                .correctFacet(
                    site,
                    idOf(site, "x1"),
                    FacetCorrection(facet = "tags", added = true, entry = CatalogueEntryRef("fake", "E2")),
                )
                .body!!
        assertEquals("Судно", made.name)
        assertEquals(listOf("E2"), tagsApi.getTag(made.key).body!!.catalogueEntries.map { it.entry })
        // The entry is a tag's now: offered as that tag, not as a new one; given again, the same tag
        assertTrue(searchController.listFacetValues(site, "tags", "vessel", 10).body!!.none { it.entry != null })
        assertEquals(
            made.key,
            corrections
                .correctFacet(
                    site,
                    idOf(site, "x1"),
                    FacetCorrection(facet = "tags", added = true, entry = CatalogueEntryRef("fake", "E2")),
                )
                .body!!
                .key,
        )
        // As it was: the entry is the other tests'
        corrections.uncorrectFacet(site, idOf(site, "x1"), "tags", made.key)
        tagCataloguesApi.bindTagEntry(TagEntryRequest(made.key, "fake", "E2", false))
    }

    /**
     * The prediction told part by part, each part with its features, what every part is worth; what a model that had
     * not seen a graded work says, read apart.
     */
    private fun predictionExplained() {
        // The prediction is told part by part, each part with its features; a page of the site gets the parts alone
        (3..8).forEach { k ->
            gradesController.rateItem(site, idOf(site, "s$k"), RatingRequest(5))
            gradesController.rateItem(site, idOf(site, "d$k"), RatingRequest(1))
        }
        inBackground {
            recommendations.retrain("books")
            workPredictions.predictNow("books")
        }
        // What every part is worth: the ranking cross-validated without it, every part measured
        val worth = inBackground { inputMeasures.worth("books")!! }
        // The parts by the keys of their labels: the site's tags a standard facet, the title the standard text
        val tagLabel = "standard:facet.${Books.TAG.key}"
        assertTrue(
            worth.full != null && worth.parts.any { it.labelKey == tagLabel && it.metrics != null },
            "parts ${worth.parts.map { it.labelKey }}",
        )
        val explained = items.getItem(site, idOf(site, "x1")).body!!.explanation
        assertTrue(
            explained.any { it.labelKey == tagLabel && it.features.isNotEmpty() },
            "parts ${explained.map { it.labelKey }}",
        )
        // A feature of a value: the facet's label and the value as the data names it
        val tagFeature = explained.single { it.labelKey == tagLabel }.features.first()
        assertEquals(tagLabel, tagFeature.labelKey)
        assertNotNull(tagFeature.value)
        assertTrue(
            explained.all { g -> ':' in g.labelKey && g.features.all { ':' in it.labelKey } },
            "every label a key: $explained",
        )
        assertTrue(
            explained.zipWithNext().all { (a, b) -> abs(a.contribution) >= abs(b.contribution) },
            "strongest first",
        )
        val onPage = explanationController.getExplanation(site, idOf(site, "x1")).body!!
        assertTrue(onPage.isNotEmpty() && onPage.all { it.features.isEmpty() }, "on a page $onPage")
        // What a model that had not seen a graded work says is read apart, fitted in the queue: being
        // fitted, the request answers so and does not wait; an ungraded work has none
        // The works of the background done before: the page asks, and the queue fits it while the page still asks
        background.run()
        assertEquals(HttpStatus.ACCEPTED, explanationController.getHeldOut(site, idOf(site, "s3")).statusCode)
        background.run()
        val heldOut = explanationController.getHeldOut(site, idOf(site, "s3"))
        assertEquals(HttpStatus.OK, heldOut.statusCode)
        assertTrue(heldOut.body!!.explanation.isNotEmpty())
        assertEquals(HttpStatus.NO_CONTENT, explanationController.getHeldOut(site, idOf(site, "x1")).statusCode)
    }

    /** The scorers compared in the background, a comparison under way answered as it stands. */
    private fun scorersCompared() {
        // The scorers are compared in the background, each one's result there once it is measured;
        // a comparison under way is answered as it stands, not started again
        val begun = comparisons.start("books", false)
        val again = comparisons.start("books", false)
        assertEquals(begun.startedAt, again.startedAt, "a second comparison started while the first was under way")
        background.run()
        // Kept as the page shows it, finished
        val comparison = comparisons.of("books", false)!!
        assertEquals(begun.startedAt, comparison.startedAt)
        assertNotNull(comparison.finishedAt)
        assertTrue(comparison.grades > 0, "measured on ${comparison.grades} grades")
        // Every scorer of the build measured
        assertTrue(comparison.scorers.size > 1, "${comparison.scorers.map { it.scorer }}")
        comparison.scorers.forEach { measured ->
            assertEquals(ScorerQuality.State.DONE, measured.state, "${measured.scorer}: ${measured.error}")
            assertTrue(measured.chosen != null && measured.millis != null, "${measured.scorer}: ${measured.chosen}")
        }
    }

    /** Graded works answered on before the model is trained again: a work told of as it is now. */
    private fun answeredBeforeTraining() {
        // Graded works answered on before the model is trained again: a tag two graded works now
        // have is a feature the kept model does not know, and a work is still told of as it is now
        corrections.correctFacet(
            site,
            idOf(site, "s4"),
            FacetCorrection(facet = "tags", added = true, name = "Совсем новый тег"),
        )
        corrections.correctFacet(
            site,
            idOf(site, "s3"),
            FacetCorrection(facet = "tags", added = true, name = "Совсем новый тег"),
        )
        val graded = pages.getPage("https://$site.example/work/s3").body!!.item!!
        assertTrue(
            graded.facets.single { it.facet == "tags" }.propertyValues.any { it.name == "Совсем новый тег" },
            "s3 ${graded.facets}",
        )
    }

    /** The other works of the series: as the works say them, as the series' page lists them. */
    private fun series() {
        // A work by the application's number of it, once written
        fun n(id: String) = idOf(site, id)
        // The other works of the series, with the user's grades
        capture("s1|Space 1|space|Starships cross the galaxy 1|Pilot/Captain|Галактика")
        capture("s2|Space 2|space|Starships cross the galaxy 2|Pilot/Captain|Галактика")
        gradesController.rateItem(site, n("s2"), RatingRequest(5))
        val series = items.getItem(site, n("s1")).body!!.series!!
        assertEquals("Галактика", series.title)
        assertEquals(listOf(n("s1"), n("s2")), series.works.map { it.work.item })
        assertEquals(5, series.works.single { it.work.item == n("s2") }.work.grade)
        assertTrue(items.getItem(site, n("s1")).body!!.related.none { it.role == ApiFacetRole.SERIES })

        // The series' page seen: a work it lists is of it, the works in its order; listed whole, a work not
        // listed is of it no more
        capture("s3|Space 0|space|Starships cross the galaxy 0|Pilot/Captain")
        captures.capturePage(CaptureRequest("https://$site.example/series/галактика", "Галактика|Starships.|s3,s2,s1"))
        val seen = items.getItem(site, n("s3")).body!!.series!!
        assertEquals(listOf(n("s3"), n("s2"), n("s1")), seen.works.map { it.work.item })
        assertEquals(listOf(1, 2, 3), seen.works.map { it.places.single().position })
        assertEquals("Starships.", seen.sites.single().description)
        assertTrue(seen.works.all { it.bySite && !it.said })
        assertTrue(seen.sites.single().seen)
        captures.capturePage(CaptureRequest("https://$site.example/series/галактика", "Галактика|Starships.|s3,s1"))
        assertEquals(null, items.getItem(site, n("s2")).body!!.series)
        assertEquals(
            listOf(n("s3"), n("s1")),
            items.getItem(site, n("s1")).body!!.series!!.works.map { it.work.item },
        )
        assertFalse(items.getItem(site, n("s1")).body!!.series!!.sites.single().stale)

        // A work met of the series after its page was read: the page is to be visited again, till it is
        capture("s9|Space 9|space|Starships cross the galaxy 9|Pilot/Captain|Галактика")
        assertTrue(items.getItem(site, n("s9")).body!!.series!!.sites.single().stale)
        captures.capturePage(CaptureRequest("https://$site.example/series/галактика", "Галактика|Starships.|s3,s1,s9"))
        assertFalse(items.getItem(site, n("s9")).body!!.series!!.sites.single().stale)
    }

    /**
     * The cards of a list with the works' grades, a work found by its title or address, a page of no work, an error.
     */
    private fun cardsAndLookups() {
        // The cards of a list get the works' grades
        gradesController.rateItem(site, idOf(site, "s1"), RatingRequest(4))
        val cards =
            pages
                .getCards(
                    CardsRequest(
                        "https://$site.example/list",
                        listOf("/work/s1", "/work/unknown", "https://elsewhere.example/work/s2"),
                    )
                )
                .body!!
        assertEquals(listOf("/work/s1"), cards.map { it.link })
        assertEquals(4, cards.single().grade)

        // A work is found by the address of its page, by its key — never by a piece of its title, which read every
        // item of a source
        assertEquals(
            listOf(idOf(site, "d3")),
            searchController.lookupItems("books", "https://$site.example/work/d3").body!!.map { it.item },
        )
        assertTrue(searchController.lookupItems("books", "lost fl").body!!.isEmpty())

        // A page of no work, and a page of no source
        assertNull(pages.getPage("https://$site.example/about").body!!.item)
        assertNotFound(Refusal.NO_SOURCE_OF_PAGE) { pages.getPage("https://nowhere.example/") }

        // An error says what is wrong: by the key of its words, filled with what was asked
        val error =
            assertThrows<Refused> {
                corrections.correctFacet(
                    site,
                    idOf(site, "x1"),
                    FacetCorrection(facet = "nope", added = true, key = "x"),
                )
            }
        assertEquals("standard:error.noField", error.refusal.key)
        assertEquals(mapOf("field" to "nope"), error.params)
    }

    @Test
    fun `a work captured just now has its texts encoded and its chances and expectation made as its page is opened`() {
        // The model of the facets learnt of works that have their texts
        catalogue()
        capture("n1|New one|space|Starships cross the galaxy, pilots fight in orbit near planets|Pilot/Captain")
        val store = stores.source(site)!!
        fun encoded() = store.textVectors.halvesOf(listOf(idOf(site, "n1")), "words")
        // Captured just now: its texts wait for the background
        assertTrue(idOf(site, "n1") !in encoded())
        // Its page opened: its texts encoded on the spot and kept, it is judged by them at once — on the page as in the
        // work's details, nothing more to come
        fun worked(facets: List<ItemFacet>) = facets.filter { it.facet == "tags" || it.facet == "pairing" }
        val page = pages.getPage("https://$site.example/work/n1")
        assertEquals(HttpStatus.OK, page.statusCode)
        assertTrue(idOf(site, "n1") in encoded())
        val judged = worked(page.body!!.item!!.facets)
        assertTrue(judged.single { it.facet == "tags" }.propertyValues.all { it.chance != null }, "judged $judged")
        val details = items.getItem(site, idOf(site, "n1"))
        assertEquals(HttpStatus.OK, details.statusCode)
        assertTrue(
            worked(details.body!!.allFacets).single { it.facet == "tags" }.propertyValues.all { it.chance != null }
        )
        // Of a model of the grades kept, its expectation made by it, the model untouched
        val type = stores.typeOf(site)
        type.models.trainedAt()?.let { trained ->
            assertTrue(details.body!!.summary.prediction != null, "the work's expectation made as it is opened")
            assertEquals(trained, type.models.trainedAt())
        }
    }
}
