package io.github.vlsergey.recommend4me.scenario.review

import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.review.EncodedReview
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The reviews of a work as the source's store of reviews keeps them, with their vectors. */
class ReviewSteps(private val stores: Stores) {
    /**
     * The work and the encoder of the vectors given its reviews, by the source and the work: a work removed has none.
     */
    private val encoded = HashMap<Pair<String, String>, Pair<Long, String>>()

    private fun store(source: String): SourceStore = stores.source(source) ?: error("No source $source")

    private fun reviewsOf(source: String, work: String) =
        store(source).let { s -> s.reviews.ofItem(s.items.idOf(work) ?: error("$source has no work $work")) }

    /** Every review of the work given a vector of the [encoder], as an encoder in use before another made them. */
    @Given("the reviews of the work {string} of {string} have vectors of the encoder {string}")
    fun encodedBy(work: String, source: String, encoder: String) {
        val reviews = reviewsOf(source, work).filter { it.textKey != null }
        assertTrue(reviews.isNotEmpty(), "the work has reviews of a text")
        encoded[source to work] = reviews.first().itemId to encoder
        store(source)
            .reviewVectors
            .save(encoder, reviews.map { EncodedReview(it.itemId, it.reviewId, it.textKey!!, FloatArray(DIM) { 1f }) })
    }

    @Then("the reviews of the work {string} of {string} have no vector of the encoder {string}")
    fun notEncodedBy(work: String, source: String, encoder: String) {
        val vectors = store(source).reviewVectors
        assertEquals(emptyMap(), vectors.of(encoder, reviewsOf(source, work)))
        assertEquals(0, vectors.countEncoded(encoder))
    }

    @Then("the reviews of the work {string} of {string} are gone with their vectors")
    fun goneWithVectors(work: String, source: String) {
        val (itemId, encoder) = encoded.getValue(source to work)
        assertEquals(emptyList(), store(source).reviews.ofItem(itemId))
        assertEquals(0, store(source).reviewVectors.countEncoded(encoder))
    }

    private companion object {
        /** The numbers of a vector of an encoder of the scenario's. */
        const val DIM = 4
    }
}
