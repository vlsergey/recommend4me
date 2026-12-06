package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.part.PieceRepository
import io.github.vlsergey.recommend4me.piece.FittedPieces
import io.github.vlsergey.recommend4me.piece.PieceProjections
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.ListIndexing
import java.util.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The pieces of the texts (docs/search.md): the projection of the pieces learnt of the type's chapters, the chapters'
 * pieces made by the stage of the chapters as it is set at nought by it, a code of every word; a text searched by
 * meaning, encoded before the projection was learnt, given its pieces of its vector kept, and they gone with the text.
 * Of a content type and a site of their own ([TYPE], [SITE]): the projection learnt sets every stage of every work of
 * its type at nought, which no other scenario's works may see.
 */
class PieceSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val projections: PieceProjections,
    private val plugins: Plugins,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val background: HeldBackground,
) {
    /** The projection of the pieces the scenario learnt. */
    private var fitted: FittedPieces? = null

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The list's index and the texts' vectors of the site's type made of what it was given. */
    private fun written(source: String) = inBackground {
        val type = stores.source(source)!!.type
        indexing.writeWaiting(type)
        textVectors.encodeNow(type)
    }

    /** A chapter of [WORDS] words drawn of the [FILLER], the [words] put at the places they are given. */
    private fun chapter(seed: Int, words: Map<Int, String>): String {
        val draw = Random(seed.toLong())
        return List(WORDS) { words[it] ?: FILLER[draw.nextInt(FILLER.size)] }.joinToString(" ")
    }

    /**
     * The works of no annotation — found by meaning by their chapters alone —, their chapters kept as the site gives
     * them. The [SAYING] chapter of the first says the [line]'s words together four times from its [FROM]th word: a
     * chapter near the line beyond what a toy encoder's full-text vectors blur, whatever rotation the centre is drawn
     * with; that of the second says them apart, at the words [APART].
     */
    @Given(
        "the site {string} has {int} works {string} of {int} chapters, the third of the first saying {string} " +
            "together four times and of the second apart"
    )
    fun voyages(source: String, count: Int, prefix: String, chapters: Int, line: String) {
        val words = line.split(" ")
        (1..count).forEach {
            val work = "$prefix$it"
            siteWorks.send(
                source,
                mapOf("work" to work, "title" to "The voyage $work", "tags" to "space", "annotation" to ""),
            )
        }
        val store = stores.source(source)!!
        (1..count).forEach { k ->
            val said =
                when (k) {
                    1 -> List(TOGETHER) { words }.flatten().withIndex().associate { (i, w) -> FROM + i to w }
                    2 -> APART.zip(words).toMap()
                    else -> emptyMap()
                }
            store.parts.save(
                idOf(source, "$prefix$k"),
                (1..chapters).map { n ->
                    val text = chapter((k - 1) * SEEDS + n, if (n == SAYING) said else emptyMap())
                    PartData("c$n", n, "Chapter $n", text, null)
                },
            )
        }
        written(source)
    }

    /**
     * A work of no chapter, of a text searched by meaning alone: the site's line of its characters, none of an empty.
     */
    @Given("the site {string} has the work {string} of no chapter, its line of characters {string}")
    fun lined(source: String, work: String, line: String) {
        siteWorks.send(
            source,
            mapOf("work" to work, "title" to "The crew", "tags" to "space", "annotation" to "", "pairings" to line),
        )
        written(source)
    }

    /** Learnt, and the chapters made by the projection of now: of a type with none at the start, by the background. */
    @When("the projection of the pieces of {string} is learnt")
    fun learnt(type: String) {
        inBackground { projections.fit(type) }
        assertNotNull(projections.of(stores.type(type)!!), "the projection learnt")
        background.run()
        fitted = projections.of(stores.type(type)!!)
    }

    @Then(
        "every chapter of the {int} works {string} of {string} has its pieces, the third of the first a code of " +
            "each of its words"
    )
    fun made(count: Int, prefix: String, source: String) {
        val store = stores.source(source)!!
        val ids = (1..count).map { idOf(source, "$prefix$it") }
        val fitted = fitted!!
        val waiting = store.parts.windows.waitingOf(ids, plugins.textEncoder()!!.windowsId, fitted.projection.key)
        assertTrue(waiting.isEmpty(), "every chapter's pieces made")
        val part = "c$SAYING"
        val codes = store.parts.pieces.of(ids.first(), listOf(part))[part]
        assertEquals(WORDS * fitted.codebook.bytes, codes?.size, "a code of every word")
    }

    /** The pieces of a text of the work, made by the projection of its vector kept: a code of each of its words. */
    @Then("the text {string} of the work {string} of {string} has {int} codes of pieces")
    fun codes(text: String, work: String, source: String, codes: Int) {
        val key = PieceRepository.textKey(text)
        val pieces = stores.source(source)!!.parts.pieces.of(idOf(source, work), listOf(key))[key]
        assertEquals(codes * fitted!!.codebook.bytes, pieces?.size, "its pieces")
    }

    @Then("the text {string} of the work {string} of {string} has no pieces")
    fun none(text: String, work: String, source: String) {
        val key = PieceRepository.textKey(text)
        assertTrue(stores.source(source)!!.parts.pieces.of(idOf(source, work), listOf(key)).isEmpty(), "its pieces")
    }

    companion object {
        /** The content type of the scenario and its site. */
        const val TYPE = "pieces"
        const val SITE = "piecesite"

        /** The words of a chapter, the chapter saying the line, and where its words are said. */
        private const val WORDS = 210
        private const val SAYING = 3
        private const val FROM = 100
        private const val TOGETHER = 4
        private val APART = listOf(20, 120, 200)

        /** The seeds of a work's chapters apart from the next's. */
        private const val SEEDS = 100

        /** The words of the chapters, the line's none of them. */
        private val FILLER =
            ("время ветер берег огонь камни дождь лодка город птица трава волна ночью песок месяц тучей полем рекой " +
                    "домой хлеба сосна")
                .split(" ")
    }
}
