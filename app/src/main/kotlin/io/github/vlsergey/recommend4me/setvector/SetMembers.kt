package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.review.ReviewVectors
import io.github.vlsergey.recommend4me.source.SourceStore
import org.springframework.stereotype.Component

/**
 * THE MEMBERS OF THE SETS of every kind, as their vectors: the screenshots by the picture encoder, the reviews one by
 * one by the text encoder.
 */
@Component
class SetMembers(private val plugins: Plugins, private val reviewVectors: ReviewVectors) {

    /** What the members of a kind of sets are encoded by: the image encoder, the text encoder — another, made again. */
    fun encoderOf(kind: SetKind): String? = kind.encoderIn(plugins)

    /** How many members the sets of [kind] of the items [ids] have now: item to it, of those of any. */
    fun sizesOf(s: SourceStore, kind: SetKind, encoder: String, ids: Collection<Long>): Map<Long, Int> =
        when (kind) {
            SetKind.SCREENS -> s.pictures.analysed.screenshotCountsOf(ids, encoder)
            SetKind.REVIEWS -> s.reviews.countsOf(ids)
        }

    /** The members of the sets of [kind] of the items [ids], as vectors by [encoder]. */
    fun members(s: SourceStore, kind: SetKind, encoder: String, ids: List<Long>): Map<Long, List<FloatArray>> =
        when (kind) {
            SetKind.SCREENS -> s.pictures.analysed.screenshots(ids, encoder)
            SetKind.REVIEWS -> {
                // Of an item's reviews word for word the same, one
                val reviews = s.reviews.ofItems(ids).mapValues { (_, list) -> list.distinctBy { it.text } }
                val encoded = reviewVectors.of(s, reviews.values.flatten())
                reviews.mapValues { (_, list) -> list.mapNotNull { encoded[it] } }
            }
        }
}
