package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.Mark
import io.github.vlsergey.recommend4me.api.model.MatchFeedbackRequest
import io.github.vlsergey.recommend4me.api.model.RatingRequest
import io.github.vlsergey.recommend4me.status.StatusController
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE PICTURES OF THE WORKS, FROM THE SITE TO THE MODEL: a site's page lists a work's pictures; they are downloaded,
 * analysed by the picture encoder — the status telling how far it is, as the analysis tells it —; the user marks a
 * picture of a graded work "I would pick the work for this", the model learns of it, a work of a picture alike shows
 * the match and one of other pictures none; a match said "not that" is no longer offered.
 */
class PictureMarksTest : TwoSitesTestBase() {
    @Autowired lateinit var status: StatusController

    @Test
    fun `pictures are downloaded and analysed, a marked one is matched in a work of a picture alike`() {
        // The marked work's picture alone of its colour; the other works' each of a colour of its own
        (1..8).forEach { k ->
            val sea = k % 2 == 0
            val colour = if (k == 2) STORM else OTHERS[k]
            alpha("pm$k|Voyage $k|${if (sea) "sea" else "land"}|A tale $k|${pictureOf(colour)}|")
            gradesController.rateItem("alpha", idOf("alpha", "pm$k"), RatingRequest(if (sea) 5 else 1))
        }
        // The catalogue the strength of a likeness is measured among: a picture alike is a surprise among many
        (1..CATALOGUE).forEach { k -> alpha("pmf$k|Other $k|land|A tale|${pictureOf(OTHERS[k % OTHERS.size] + k)}|") }
        alpha("pmx|Gale|sea|A tale of a gale|${pictureOf(STORM + 1)}|")
        alpha("pmy|Barn|land|A tale of a barn|${pictureOf(FARM)}|")
        background.run()

        // Downloaded and analysed, as the analysis told it: none left waiting
        val pictures = status.getStatus().body!!.work.single { it.name == "pictures" }
        assertTrue(pictures.done >= CATALOGUE + 10, "analysed ${pictures.done} of ${pictures.total}")
        assertEquals(pictures.done + (pictures.failed ?: 0), pictures.total)

        val marked = idOf("alpha", "pm2")
        assertEquals(204, marksController.markPicture("alpha", marked, 0, Mark(1)).statusCode.value())
        model.trainModel("books")
        background.run()

        val gale = items.getItem("alpha", idOf("alpha", "pmx")).body!!
        val match = gale.pictureMatches.singleOrNull { it.markItem == marked }
        assertTrue(match != null, "the gale's picture matched the marked one: ${gale.pictureMatches}")
        assertEquals(1, match.mark)
        assertTrue(
            items.getItem("alpha", idOf("alpha", "pmy")).body!!.pictureMatches.none { it.markItem == marked },
            "the barn's picture is not alike the storm",
        )

        // "Not that": the match no longer offered as one
        val feedback =
            MatchFeedbackRequest(
                kind = MatchFeedbackRequest.Kind.PICTURE,
                markSource = "alpha",
                markItem = marked,
                markRef = "0",
                matchSource = "alpha",
                matchItem = idOf("alpha", "pmx"),
                matchRef = match.position.toString(),
                verdict = -1,
            )
        assertEquals(204, marksController.giveMatchFeedback(feedback).statusCode.value())
        background.run()
        assertTrue(
            items.getItem("alpha", idOf("alpha", "pmx")).body!!.pictureMatches.none {
                it.markItem == marked && it.verdict != -1
            },
            "a match said not alike is no longer offered as one",
        )

        marksController.unmarkPicture("alpha", marked, 0)
        (1..8).forEach { gradesController.unrateItem("alpha", idOf("alpha", "pm$it"), null) }
    }

    private companion object {
        const val STORM = 0x182848
        const val FARM = 0x40A030
        const val CATALOGUE = 30
        val OTHERS = listOf(0xC03020, 0x20C0B0, 0xB0B020, 0x9030C0, 0xE08040, 0x30E070, 0x7070F0, 0xF070B0, 0x606060)
    }
}
