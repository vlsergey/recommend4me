package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.database.WholeGrant
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.fulltext.FullTextNearest
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.part.PieceRepository
import io.github.vlsergey.recommend4me.piece.PieceProjections
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.search.Search
import io.github.vlsergey.recommend4me.search.SearchPieces
import io.github.vlsergey.recommend4me.search.WindowTexts
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.task.Task
import io.github.vlsergey.recommend4me.task.WholeKind
import io.github.vlsergey.recommend4me.task.inBackground
import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * The search by meaning and the pieces of the texts, end to end (docs/search.md): the centre of the windows and the
 * projection of the pieces learnt of the type's chapters, the chapters' full-text vectors and pieces made by the stage
 * of the chapters as it is set at nought by them, and a search finding the works by the full-text vectors and reading
 * their pieces — the work whose chapter says the line's words together above the one that says them apart, the place of
 * them found. Of a content type and a site of its own ([TYPE], [SITE]): the projection learnt sets every stage of every
 * work of its type at nought, which no other class's works may see.
 */
class SearchPiecesTest : SiteTestBase() {
    companion object {
        const val TYPE = "pieces"
        const val SITE = "piecesite"

        /** The work of a text searched by meaning alone, and that text: the site's line of its characters. */
        const val LINED = "spcline"
        const val LINE = "pairings"
    }

    override val site = SITE

    @Autowired lateinit var projections: PieceProjections

    @Autowired lateinit var search: Search

    @Autowired lateinit var centres: FullTextCentres

    @Autowired lateinit var plugins: Plugins

    @Autowired lateinit var meaning: FullTextNearest

    @Autowired lateinit var windowTexts: WindowTexts

    private val ids = (1..5).map { "spc$it" }

    /** The words of the chapters, the line's none of them. */
    private val filler =
        ("время ветер берег огонь камни дождь лодка город птица трава волна ночью песок месяц тучей полем рекой " +
                "домой хлеба сосна")
            .split(" ")

    /** A chapter of 210 words drawn of the [filler], the [words] put at the places they are given. */
    /** The windows nearest to the [line] by meaning, as the search reads them. */
    private fun nearest(line: String) =
        WholeReads.granted(WholeGrant.SEARCH_BY_MEANING) { reads ->
            meaning.nearest(reads, stores.type(TYPE)!!, textVectors.query(line)!!)
        }

    private fun chapter(seed: Int, words: Map<Int, String> = emptyMap()): String {
        val draw = Random(seed.toLong())
        return List(210) { words[it] ?: filler[draw.nextInt(filler.size)] }.joinToString(" ")
    }

    @Test
    fun `the pieces of the chapters made by the projection learnt, and the place of a line found by them`() {
        val store = stores.source(site)!!
        // No annotation: the works found by meaning by their chapters alone
        ids.forEach { capture("$it|The voyage $it|space|||") }
        // And a work of no chapter, of a text searched by meaning alone, encoded before the projection is learnt
        capture("$LINED|The crew|space||Pilot/Captain")
        val ids = ids.map { idOf(site, it) } // the works by the application's numbers of them, in the same order
        ids.forEachIndexed { k, id ->
            store.parts.save(
                id,
                (1..12).map { n ->
                    val words =
                        when {
                            // The line's words together, four times: a chapter near the line beyond what a toy
                            // encoder's full-text vectors blur, whatever rotation the centre is drawn with
                            id == ids[0] && n == 3 ->
                                List(4) { listOf("маяки", "рифов", "бухта") }
                                    .flatten()
                                    .withIndex()
                                    .associate { (k, w) ->
                                        100 + k to w
                                    }
                            id == ids[1] && n == 3 -> mapOf(20 to "маяки", 120 to "рифов", 200 to "бухта")
                            else -> emptyMap()
                        }
                    PartData("c$n", n, "Chapter $n", chapter(k * 100 + n, words), null)
                },
            )
        }
        refresh(store)
        inBackground { projections.fit(TYPE) }
        assertNotNull(projections.of(stores.type(TYPE)!!), "the projection learnt")
        // The chapters made by the projection of now: of a type with none at the start, learnt again by the background
        background.run()
        val fitted = projections.of(stores.type(TYPE)!!)!!

        val encoder = plugins.textEncoder()!!
        assertTrue(
            store.parts.windows.waitingOf(ids, encoder.windowsId, fitted.projection.key).isEmpty(),
            "every chapter's pieces made",
        )
        val codes = store.parts.pieces.of(ids[0], listOf("c3"))["c3"]
        assertEquals(210 * fitted.codebook.bytes, codes?.size, "a code of every word")
        val found = search.search(TYPE, "маяки рифов бухта", "ru", rerank = false, learnt = false)!!
        val together = ItemKey(site, ids[0])
        val apart = ItemKey(site, ids[1])
        // Found by meaning by the full-text vectors of the windows: of the work saying the words together, its chapter
        // of them
        assertEquals("part:c3", found.nearest[together]?.field)
        fun piecesOf(key: ItemKey) = found.features[key]?.get(SearchPieces.PIECES) ?: 0.0
        assertTrue(piecesOf(together) > piecesOf(apart), "${piecesOf(together)} against ${piecesOf(apart)}")
        val place = assertNotNull(found.places[together])
        assertEquals("part:c3", place.field)
        assertEquals(listOf(100, 101, 102), place.marked)

        // The windows nearest read as the reranker reads them: of the chapter's own text, by their characters
        val near = nearest("маяки рифов бухта")
        val window = near.windows.first { it.key == together }
        val text = assertNotNull(windowTexts.of(listOf(window))[window])
        assertTrue("маяки рифов бухта" in text, text)

        // A search reading twice the windows the centre was learnt with: one learnt anew of what the type has now
        val type = stores.type(TYPE)!!
        fun planned() = tasks.planned.any { it.work == Task(WholeKind.FIT_FULL_TEXT_CENTRE, type = TYPE) }
        // The centre as the background leaves it: what another class's works of the type made learnt anew too
        background.run()
        val centre = centres.of(type)!!
        centres.read(type, 2 * centre.corpus - 1)
        assertTrue(!planned(), "not before")
        centres.read(type, 2 * centre.corpus)
        assertTrue(planned(), "learnt anew")
        background.run()
        assertTrue(centres.of(type)!!.key != centre.key, "a centre of its own")
        lineMadeThenGone(store, fitted.codebook.bytes)
    }

    /**
     * Of the text searched by meaning of the work [LINED], encoded before the projection was learnt: its pieces made by
     * the projection, of its vector kept — two words, two codes of [bytes] each —, the work found by meaning by it; the
     * text gone of the work's page, its pieces and its full-text vectors gone with its vector, the work found by
     * meaning by it no more.
     */
    private fun lineMadeThenGone(store: SourceStore, bytes: Int) {
        val lined = idOf(site, LINED)
        val line = PieceRepository.textKey(LINE)
        assertEquals(2 * bytes, store.parts.pieces.of(lined, listOf(line))[line]?.size, "its pieces")
        val ofLine = ItemKey(site, lined)
        assertTrue(nearest("Pilot Captain").windows.any { it.key == ofLine }, "found by meaning by its text")
        capture("$LINED|The crew|space||")
        refresh(store)
        background.run()
        assertTrue(store.parts.pieces.of(lined, listOf(line)).isEmpty(), "its pieces gone")
        assertTrue(nearest("Pilot Captain").windows.none { it.key == ofLine }, "found by meaning by it no more")
    }
}
