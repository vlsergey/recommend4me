package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.review.ReviewVectors
import io.github.vlsergey.recommend4me.source.SourceStore
import org.springframework.stereotype.Component

/**
 * THE MEMBERS OF THE SETS of every kind, as their vectors: the screenshots by the picture encoder, the reviews one by
 * one and the windows of the text by the text encoder.
 */
@Component
class SetMembers(private val plugins: Plugins, private val reviewVectors: ReviewVectors) {

    /**
     * What the members of a kind of sets are encoded by: the image encoder, the text encoder, and of the chapters its
     * windows ([io.github.vlsergey.recommend4me.encoder.TextEncoder.windowsId]) — cut otherwise, made again.
     */
    fun encoderOf(kind: SetKind): String? =
        when (kind) {
            SetKind.SCREENS -> plugins.imageEncoder()?.id
            SetKind.REVIEWS -> plugins.textEncoder()?.id
            SetKind.PARTS -> plugins.textEncoder()?.windowsId
        }

    /** How many members the sets of [kind] of the items [ids] have now: item to it, of those of any. */
    fun sizesOf(s: SourceStore, kind: SetKind, encoder: String, ids: Collection<Long>): Map<Long, Int> =
        when (kind) {
            SetKind.SCREENS -> s.pictures.analysed.screenshotCountsOf(ids, encoder)
            SetKind.REVIEWS -> s.reviews.countsOf(ids)
            SetKind.PARTS -> s.parts.windows.windowCountsOf(ids, encoder)
        }

    /** How many members the sets of [kind] of every item of the source have in all: counted, no row read. */
    fun total(s: SourceStore, kind: SetKind, encoder: String): Long =
        when (kind) {
            SetKind.SCREENS -> s.pictures.analysed.screenshotTotal(encoder)
            SetKind.REVIEWS -> s.reviews.total()
            SetKind.PARTS -> s.parts.windows.windowTotal(encoder)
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
            SetKind.PARTS -> s.parts.windows.windows(ids, encoder)
        }

    /** [n] members of the sets of [kind] of the source drawn at random, as vectors by [encoder]. */
    fun sample(s: SourceStore, kind: SetKind, encoder: String, n: Int): List<FloatArray> =
        when (kind) {
            SetKind.SCREENS -> s.pictures.analysed.sample(n, encoder)
            SetKind.REVIEWS -> reviewVectors.of(s, s.reviews.sample(n).distinctBy { it.text }).values.toList()
            SetKind.PARTS -> s.parts.windows.sample(n, encoder)
        }
}
