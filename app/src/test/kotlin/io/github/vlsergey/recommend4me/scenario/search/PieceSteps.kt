package io.github.vlsergey.recommend4me.scenario.search

import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.PartData
import java.util.Random

/**
 * The works of the scenario of the pieces of the texts (docs/search.md) as their site gives them: their chapters, of
 * which the background learns the centre of the windows of the type and makes the chapters' full-text vectors, and a
 * text searched by meaning. Of a content type and a site of their own ([TYPE], [SITE]): the centre learnt sets every
 * chapter of its type to be encoded anew, which no other scenario's works may see.
 */
class PieceSteps(
    private val siteWorks: SiteWorkSteps,
    private val background: HeldBackground,
) {
    /** A chapter of [WORDS] words drawn of the [FILLER], the [words] put at the places they are given. */
    private fun chapter(seed: Int, words: Map<Int, String>): String {
        val draw = Random(seed.toLong())
        return List(WORDS) { words[it] ?: FILLER[draw.nextInt(FILLER.size)] }.joinToString(" ")
    }

    /**
     * The works of no annotation — found by meaning by their chapters alone —, their chapters as the site's page of
     * them gives them, everything that follows done. The [SAYING] chapter of the first says the [line]'s words together
     * four times from its [FROM]th word: a chapter near the line beyond what a toy encoder's full-text vectors blur,
     * whatever rotation the centre is drawn with; that of the second says them apart, at the words [APART].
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
        (1..count).forEach { k ->
            val said =
                when (k) {
                    1 -> List(TOGETHER) { words }.flatten().withIndex().associate { (i, w) -> FROM + i to w }
                    2 -> APART.zip(words).toMap()
                    else -> emptyMap()
                }
            siteWorks.sendChapters(
                source,
                "$prefix$k",
                (1..chapters).map { n ->
                    val text = chapter((k - 1) * SEEDS + n, if (n == SAYING) said else emptyMap())
                    PartData("c$n", n, "Chapter $n", text, null)
                },
            )
        }
        background.run()
    }

    /**
     * A work of no chapter, of a text searched by meaning alone: the site's line of its characters, none of an empty;
     * everything that follows done.
     */
    @Given("the site {string} has the work {string} of no chapter, its line of characters {string}")
    fun lined(source: String, work: String, line: String) {
        siteWorks.send(
            source,
            mapOf("work" to work, "title" to "The crew", "tags" to "space", "annotation" to "", "pairings" to line),
        )
        background.run()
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
