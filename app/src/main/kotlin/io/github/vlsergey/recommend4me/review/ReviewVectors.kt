package io.github.vlsergey.recommend4me.review

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.vector.ByteVectors
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(ReviewVectors::class.java)

/**
 * THE VECTORS OF THE REVIEWS by the text encoder in use: a review WHOLE, one vector ([ReviewRepository.textOf]), every
 * review its own, kept in the source's store of reviews ([ReviewVectorRepository]) — a review of the same words as
 * another encoded apart (owner, 2026-12-05: no sharing of the vectors by their texts, what is kept and what is not told
 * by the review alone).
 */
@Component
class ReviewVectors(private val plugins: Plugins) {

    /** The vector of every review of a text, those not kept yet — or of a text edited since — encoded now. */
    fun of(store: SourceStore, reviews: Collection<StoredReview>): Map<StoredReview, FloatArray> {
        val encoder = plugins.textEncoder() ?: return emptyMap()
        val kept = store.reviewVectors.of(encoder.id, reviews)
        val missing = reviews.filter { it.textKey != null && it !in kept }.distinct()
        return if (missing.isEmpty()) kept else kept + encode(store, encoder, missing)
    }

    /**
     * The [missing] reviews encoded and kept, by review: as kept, a byte a number, what a reader of them later reads.
     */
    private fun encode(
        store: SourceStore,
        encoder: TextEncoder,
        missing: List<StoredReview>,
    ): Map<StoredReview, FloatArray> {
        val progress = LoggedProgress(log, "${store.id}: reviews encoded", missing.size.toLong())
        val made = HashMap<StoredReview, FloatArray>()
        missing.chunked(PART).forEach { list ->
            val vectors = encoder.encode(list.map { it.text })
            val rows = list.mapIndexed { i, r -> r to (vectors[i] ?: FloatArray(encoder.dim)) }
            store.reviewVectors.save(
                encoder.id,
                rows.map { (r, v) -> EncodedReview(r.itemId, r.reviewId, r.textKey!!, v) },
            )
            rows.forEach { (r, v) -> made[r] = ByteVectors.unpack(ByteVectors.pack(v)) }
            progress.advance(list.size.toLong())
        }
        if (missing.size > PART) progress.ended()
        return made
    }

    /**
     * The vectors of the reviews kept already, nothing encoded now: a reader that can do without the rest for a while —
     * they are encoded in the background — and must not wait for them.
     */
    fun cached(store: SourceStore, reviews: Collection<StoredReview>): Map<StoredReview, FloatArray> =
        plugins.textEncoder()?.let { store.reviewVectors.of(it.id, reviews) }.orEmpty()

    private companion object {
        /** The reviews encoded at once. */
        const val PART = 2048
    }
}
