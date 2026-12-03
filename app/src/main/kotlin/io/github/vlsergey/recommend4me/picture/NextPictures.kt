package io.github.vlsergey.recommend4me.picture

import io.github.vlsergey.recommend4me.encoder.ImageEncoder
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListPredictions
import java.time.Instant

/**
 * The next pictures of every source to download and analyse, the sources that have work sharing it: of each, the graded
 * works' first, then by prediction, then the newest.
 */
internal class NextPictures(private val stores: Stores, private val indexes: ListIndexes) {

    /**
     * The next pictures due by [dueBy], [limit] at most, but those of [skip] (source, item, position): those in flight.
     */
    fun of(
        encoder: ImageEncoder,
        limit: Int,
        skip: Set<Pair<String, Pair<Long, Int>>>,
        dueBy: Instant,
    ): List<PictureJob> {
        val perSource = stores.sources.map { s -> ofSource(s, encoder, limit, skip, dueBy) }.filter { it.isNotEmpty() }
        if (perSource.isEmpty()) return emptyList()
        val share = (limit / perSource.size).coerceAtLeast(1)
        return perSource.flatMap { it.take(share) }.take(limit)
    }

    /**
     * The next pictures of the source due by [dueBy], [limit] at most: those of the graded works first — their
     * originals too, when kept — then of the rest by prediction.
     */
    private fun ofSource(
        s: SourceStore,
        encoder: ImageEncoder,
        limit: Int,
        skip: Set<Pair<String, Pair<Long, Int>>>,
        dueBy: Instant,
    ): List<PictureJob> {
        val best = s.ratings.all().groupBy { it.itemId }.mapValues { (_, list) -> list.maxOf { it.grade } }
        val keep = best.filterValues { it >= PictureService.KEEP_FROM }.keys
        val graded = s.pictures.queue.pendingOf(best.keys.sorted(), encoder.id, keep, limit, dueBy)
        val rest =
            if (graded.size >= limit) emptyList()
            else {
                val todo = s.pictures.queue.itemsWithPending(encoder.id, dueBy) - best.keys
                // As the index of the list keeps them
                val predictions =
                    indexes.of(s.type).searching { ListPredictions.ofEvery(it, s.id) }.mapValues { it.value.score }
                val order = todo.sortedByDescending { predictions[it] ?: Double.NEGATIVE_INFINITY }.take(limit)
                s.pictures.queue.pendingOf(order, encoder.id, emptySet(), limit - graded.size, dueBy)
            }
        return (graded + rest).map { PictureJob(s, it, it.itemId in keep) }.filter { it.key !in skip }
    }
}
