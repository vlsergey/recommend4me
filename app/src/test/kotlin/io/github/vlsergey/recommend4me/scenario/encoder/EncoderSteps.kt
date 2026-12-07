package io.github.vlsergey.recommend4me.scenario.encoder

import io.cucumber.java.After
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.api.model.DatabaseStatement
import io.github.vlsergey.recommend4me.database.DatabaseQueries
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.review.EncodedReview
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The encoder of the texts as the user has it: its model in the folder of the models, or not there yet; and what an
 * encoder the user had before — an update of the plugins put another in its place — left of its vectors.
 */
class EncoderSteps(
    private val encoder: SitePlugins.WordsEncoder,
    private val model: ModelController,
    private val stores: Stores,
    private val queries: DatabaseQueries,
) {
    /** The model of the texts not in the folder of the models, as on the first start before the user put it there. */
    @Given("the model of the texts is not in the folder of the models")
    fun missing() {
        encoder.inFolder = false
    }

    @Then("the page of the model of {string} tells the model of the texts is not found")
    fun notFound(type: String) = assertEquals(false, model.getModel(type).body!!.textEncoderReady)

    /**
     * What an encoder of the texts the user had before left of the site's short texts and its values' names — an outer
     * state: an update of the plugins put another encoder in its place, and the vectors it made are no texts' the
     * application encodes any more. Written as whoever fixes the data by hand writes, through the screen of the
     * database.
     */
    @Given(
        "an encoder of the texts no longer in use left its vectors of the short texts and the values' names of {string}"
    )
    fun leftOfTexts(source: String) {
        listOf(
                "INSERT INTO phrase_vector (text_key, encoder, vec) VALUES (-9001, '$RETIRED', X'00')",
                "INSERT INTO facet_value_vector (facet, value_key, encoder, name_hash, vec) " +
                    "VALUES ('retiring', 'a', '$RETIRED', 'h', X'00')",
            )
            .forEach { sql ->
                assertNull(queries.executeDatabase(DatabaseStatement("$source/source", sql)).body!!.error, sql)
            }
    }

    /**
     * What an encoder of the texts the user had before left of the reviews of the work: every review of a text given a
     * vector of it — an outer state, as of the short texts.
     */
    @Given("an encoder of the texts no longer in use left its vectors of the reviews of the work {string} of {string}")
    fun leftOfReviews(work: String, source: String) {
        val store = stores.source(source) ?: error("No source $source")
        val reviews = store.reviews.ofItem(store.items.idOf(work) ?: error("$source has no work $work"))
        val ofText = reviews.filter { it.textKey != null }
        assertTrue(ofText.isNotEmpty(), "the work has reviews of a text")
        store.reviewVectors.save(
            RETIRED,
            ofText.map { EncodedReview(it.itemId, it.reviewId, it.textKey!!, FloatArray(DIM) { 1f }) },
        )
    }

    /** The model of the texts in its folder again after every scenario, whatever it did. */
    @After
    fun inFolder() {
        encoder.inFolder = true
    }

    private companion object {
        /** The encoder no longer in use. */
        const val RETIRED = "retired"

        /** The numbers of a vector of the encoder no longer in use. */
        const val DIM = 4
    }
}
