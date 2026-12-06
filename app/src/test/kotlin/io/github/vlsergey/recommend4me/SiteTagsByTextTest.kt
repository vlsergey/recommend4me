package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.api.model.TagByText
import io.github.vlsergey.recommend4me.api.model.TagByTextAnswer
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.piece.PieceProjections
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.search.PieceSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * The tags a work's own text says: each with the place that says it — its best span of the pieces of a chapter, as the
 * search finds the place of a line, the words of its name marked —, the user's answers on them — yes, not enough, wrong
 * — and the tags above and under the ones answered. Of the content type of the pieces and its site ([PieceSteps.TYPE]):
 * a projection of the pieces learnt sets every stage of every work of its type at nought.
 */
class SiteTagsByTextTest : SiteTestBase() {
    override val site = PieceSteps.SITE

    @Autowired lateinit var projections: PieceProjections

    private val road =
        "The road was long, and the travellers walked it for days through the rain and the wind, " +
            "past villages and farms and forests and the nests of wyverns, " +
            "their boots wet and their packs heavy, " +
            "saying little to one another as the miles went by."
    private val dragonsText =
        "Wyverns flew over the castle, wyverns everywhere: the great wyverns of the north circled the towers, " +
            "breathing fire on the walls, and the little wyverns of the hills followed them, screeching, " +
            "while the guards hid."
    private val shipsText =
        "Galleons sailed among the stars, galleons of cosmos with silver hulls, carrying their crews from one " +
            "star to the next, and the galleons of the fleet kept watch at the edge of the system, " +
            "waiting for the galleons of the enemy."

    /** The chapters of the work whose tags are found, in order. */
    private val texts
        get() = listOf(road, dragonsText, shipsText)

    @Test
    fun `the tags a work's own text says, each with its place, and the user's three answers on them`() {
        val store = stores.source(site)!!
        // Works the site gives tags: the tags' names are what the text is held against
        capture("tt1|Wyverns|wyverns,cosmos||")
        capture("tt2|Galleons|galleons||")
        capture("tt3|A tale|||")
        capture("tt4|A long road|||")
        // Chapters enough for the projection of the pieces to be learnt of: a piece a word, 200 of a chapter read
        store.parts.save(idOf(site, "tt4"), (1..55).map { PartData("r$it", it, "Road $it", filler(it), null) })
        chapters(store, *texts.toTypedArray())
        inBackground { projections.fit(PieceSteps.TYPE) }
        // The chapters' windows and pieces made by the projection, the tags' names' pieces by it
        background.run()
        refresh(store)
        val wyverns = closestTags()
        placeMoved(store, wyverns)
        answeredOn(store, wyverns.key)
    }

    /** A chapter of 210 words of no tag's name. */
    private fun filler(seed: Int): String {
        val words =
            "time wind shore fire stones rain boat town bird grass wave night sand moon cloud field river".split(" ")
        val draw = java.util.Random(seed.toLong())
        return List(210) { words[draw.nextInt(words.size)] }.joinToString(" ")
    }

    /** The chapters of the work tt3, one of each text, saved and made as the background makes them. */
    private fun chapters(store: SourceStore, vararg texts: String) {
        store.parts.save(
            idOf(site, "tt3"),
            texts.mapIndexed { i, text -> PartData("c${i + 1}", i, "Chapter ${i + 1}", text, null) },
        )
        background.run()
    }

    /** The tags by the text of the work tt3. */
    private fun list() = tagsByText.getTagsByText(site, idOf(site, "tt3")).body!!

    /**
     * The tags the text says, each with its place — the words of its name marked —; "not enough" offers the place for
     * the tag no more, another place of it offered. The tag of wyverns as offered first.
     */
    private fun closestTags(): TagByText {
        val first = list()
        assertTrue(!first.pending && !first.fitted && first.tags.isNotEmpty(), "list $first")
        val wyverns = first.tags.single { it.name == "Wyverns" }
        // A chapter that says the tag's name: of the road, or of the dragons
        val chapter = texts.indexOfFirst { wyverns.quote in it }
        assertEquals("c${chapter + 1}" to "Chapter ${chapter + 1}", wyverns.part to wyverns.partTitle, wyverns.quote)
        val marked = wyverns.highlights.map { wyverns.quote.substring(it.start, it.end) }
        assertEquals(listOf("wyverns"), marked.map { it.lowercase() }.distinct(), "marked $marked")
        // Not enough: the place is offered for the tag no more, nothing learnt; another place of it is
        val enough =
            tagsByText.answerTagByText(
                site,
                idOf(site, "tt3"),
                TagByTextAnswer(
                    wyverns.key,
                    wyverns.part,
                    wyverns.from,
                    wyverns.to,
                    TagByTextAnswer.Verdict.ENOUGH_NOT,
                ),
            )
        // Of no yes, nothing made of the facet
        assertEquals(200 to emptyList(), enough.statusCode.value() to enough.body)
        val again = list().tags.single { it.key == wyverns.key }
        assertTrue(again.quote != wyverns.quote, "the place answered on offered again: ${again.quote}")
        return wyverns
    }

    /**
     * The answer is on the place itself, by the hash of its text: words put before it in its chapter, its pieces moved,
     * the same place stays not offered.
     */
    private fun placeMoved(store: SourceStore, wyverns: TagByText) {
        val moved = texts.map { if (wyverns.quote in it) "A new beginning. $it" else it }
        chapters(store, *moved.toTypedArray())
        assertTrue(list().tags.none { it.key == wyverns.key && it.quote == wyverns.quote }, "list ${list()}")
    }

    /**
     * The user's answers: yes, the tag the work's; a tag above one the work has or under one it has not never asked;
     * wrong, the model fitted on both kinds of answers; a place there is not, nothing kept.
     */
    private fun answeredOn(store: SourceStore, wyverns: String) {
        val tt3 = idOf(site, "tt3")
        // Yes: the tag is the work's, answered on it, offered no more
        val galleons = list().tags.single { it.name == "Galleons" }
        val yes =
            tagsByText.answerTagByText(
                site,
                tt3,
                TagByTextAnswer(galleons.key, galleons.part, galleons.from, galleons.to, TagByTextAnswer.Verdict.YES),
            )
        // What the yes made of the facet of tags, for the page to show it at once
        assertTrue(yes.body!!.single().answers.any { it.key == galleons.key && it.added }, "answered ${yes.body}")
        assertTrue(
            store.corrections.facetsOf(tt3).any {
                it.facet == "tags" && it.key == galleons.key && it.added
            }
        )
        assertTrue(list().tags.none { it.key == galleons.key })
        val cosmos = list().tags.single { it.name == "Cosmos" }
        hierarchyNotAsked(tt3, galleons, cosmos, wyverns)
        // Wrong: of answers of both kinds the model is fitted, and every tag offered has its chance
        assertEquals(
            200,
            tagsByText
                .answerTagByText(
                    site,
                    tt3,
                    TagByTextAnswer(cosmos.key, cosmos.part, cosmos.from, cosmos.to, TagByTextAnswer.Verdict.WRONG),
                )
                .statusCode
                .value(),
        )
        inBackground { textTags.fit() }
        val fitted = list()
        assertTrue(fitted.fitted && fitted.tags.all { it.chance != null }, "list $fitted")
        // No such place: nothing kept
        assertNotFound(Refusal.NO_SUCH_TAG) {
            tagsByText.answerTagByText(
                site,
                tt3,
                TagByTextAnswer(wyverns, "c1", 9000, 9008, TagByTextAnswer.Verdict.YES),
            )
        }
    }

    /**
     * Of the tags' hierarchy: a tag above one the work [tt3] has, it has — not asked; and a tag under one it has not,
     * it has not either; the answers telling the page so.
     */
    private fun hierarchyNotAsked(tt3: Long, galleons: TagByText, cosmos: TagByText, wyverns: String) {
        tagsApi.relateTags(TagRelationRequest(galleons.key, cosmos.key, TagRelation.PARENT))
        assertTrue(list().tags.none { it.key == cosmos.key }, "list ${list()}")
        // The answer tells the page the tag above it is the work's by it
        val above =
            corrections.correctFacet(site, tt3, FacetCorrection(facet = "tags", added = true, key = galleons.key))
        assertEquals(listOf(cosmos.key), above.body!!.facets.single().implied.map { it.key })
        tagsApi.relateTags(TagRelationRequest(galleons.key, cosmos.key, TagRelation.NONE))
        // And a tag under one the work has not, it has not either
        assertTrue(list().tags.any { it.key == wyverns }, "list ${list()}")
        tagsApi.relateTags(TagRelationRequest(wyverns, cosmos.key, TagRelation.PARENT))
        val denied =
            corrections.correctFacet(site, tt3, FacetCorrection(facet = "tags", added = false, key = cosmos.key))
        assertTrue(list().tags.none { it.key == wyverns }, "list ${list()}")
        // The answer tells the page the tag under it is shown no more
        assertTrue(wyverns in denied.body!!.facets.single().hidden, "hidden ${denied.body}")
        corrections.uncorrectFacet(site, tt3, "tags", cosmos.key)
        tagsApi.relateTags(TagRelationRequest(wyverns, cosmos.key, TagRelation.NONE))
    }
}
