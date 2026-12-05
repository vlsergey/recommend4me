package io.github.vlsergey.recommend4me.review

import io.github.vlsergey.recommend4me.source.ReviewData
import io.github.vlsergey.recommend4me.vector.Vectors
import java.time.Instant
import kotlin.concurrent.withLock
import kotlin.random.Random
import org.rocksdb.WriteBatch

data class StoredReview(
    val itemId: Long,
    val reviewId: String,
    val author: String?,
    val stars: Double?,
    val content: String,
    val postedAt: Instant?,
) {
    /** The review as the model reads it ([ReviewRepository.textOf]): empty of a review of no text. */
    val text: String
        get() = ReviewRepository.textOf(content)

    /** The key of its [text], what its vector is told made of; none of a review of no text. */
    val textKey: Long?
        get() = text.takeIf { it.isNotEmpty() }?.let(Vectors::keyOf)
}

/**
 * The opinions of other people about the items of one source — reviews, comments —, kept in its store of reviews
 * ([ReviewStore]) by the item and the review: an item's read by a pass over its keys alone.
 */
class ReviewRepository(private val store: ReviewStore) {

    /**
     * The [reviews] of the item kept, a review of its id written anew — its author and date as first kept, its stars
     * and text as now (its author may have edited it); whether any was new or other than kept.
     */
    fun save(itemId: Long, reviews: List<ReviewData>): Boolean =
        store.writing.withLock {
            val kept = ofItem(itemId).associateBy { it.reviewId }
            val written = reviews.associateBy { it.id.take(ID_LENGTH) }
            val other = written.any { (id, r) ->
                kept[id].let { it == null || it.content != r.content || it.stars != r.stars }
            }
            WriteBatch().use { batch ->
                written.forEach { (id, r) ->
                    val was = kept[id]
                    val author = was?.author ?: r.author?.take(AUTHOR_LENGTH)
                    val bytes = ReviewRecord.bytesOf(author, r.stars, was?.postedAt ?: r.postedAt, r.content)
                    batch.put(store.reviews, ReviewStore.reviewKey(itemId, id), bytes)
                }
                store.addTo(batch, ReviewStore.REVIEWS, written.keys.count { it !in kept }.toLong())
                store.write(batch)
            }
            other
        }

    fun ids(itemId: Long): Set<String> = buildSet {
        store.forEachIn(store.reviews, ReviewStore.itemKey(itemId), ReviewStore.afterItem(itemId)) { key, _ ->
            add(ReviewStore.ofReviewKey(key).second)
        }
    }

    /** The reviews of an item, newest first. */
    fun ofItem(itemId: Long): List<StoredReview> = buildList {
        store.forEachIn(store.reviews, ReviewStore.itemKey(itemId), ReviewStore.afterItem(itemId)) { key, v ->
            add(ReviewRecord.of(itemId, ReviewStore.ofReviewKey(key).second, v))
        }
    }
        .sortedWith(compareByDescending<StoredReview, Instant?>(nullsFirst()) { it.postedAt })

    /** The reviews of the items [itemIds], an item after another in the order of their keys, by item; of none none. */
    fun ofItems(itemIds: Collection<Long>): Map<Long, List<StoredReview>> =
        itemIds.distinct().sorted().associateWith(::ofItem).filterValues { it.isNotEmpty() }

    /**
     * The reviews [refs] (item, review) read together, by their refs; a ref of none left out. One MultiGet: the store
     * sorts the keys itself, reading its files one way along the disk.
     */
    fun of(refs: Collection<Pair<Long, String>>): Map<Pair<Long, String>, StoredReview> {
        val asked = refs.distinct()
        if (asked.isEmpty()) return emptyMap()
        val values =
            store.db.multiGetAsList(
                List(asked.size) { store.reviews },
                asked.map { (item, review) -> ReviewStore.reviewKey(item, review) },
            )
        return asked.indices
            .mapNotNull { i -> values[i]?.let { asked[i] to ReviewRecord.of(asked[i].first, asked[i].second, it) } }
            .toMap()
    }

    /** How many reviews the items [ids] have: item to it, of those of any. */
    fun countsOf(ids: Collection<Long>): Map<Long, Int> =
        ids.distinct().associateWith(::countOf).filterValues { it > 0 }

    /** How many reviews the source's items have in all, as the writes told it: nothing counted. */
    fun total(): Long = store.count(ReviewStore.REVIEWS)

    fun countOf(itemId: Long): Int {
        var n = 0
        store.forEachIn(store.reviews, ReviewStore.itemKey(itemId), ReviewStore.afterItem(itemId)) { _, _ -> n++ }
        return n
    }

    /** [n] reviews of the catalogue drawn at random, in one pass over them all: those with a text. */
    fun sample(n: Int, random: Random = Random.Default): List<StoredReview> {
        val drawn = ArrayList<StoredReview>(n)
        var seen = 0L
        store.db.newIterator(store.reviews).use { cursor ->
            cursor.seekToFirst()
            while (cursor.isValid) {
                val at = if (drawn.size < n) drawn.size.toLong() else random.nextLong(seen + 1)
                if (at < n) {
                    val (item, review) = ReviewStore.ofReviewKey(cursor.key())
                    val r = ReviewRecord.of(item, review, cursor.value())
                    if (at == drawn.size.toLong()) drawn += r else drawn[at.toInt()] = r
                }
                seen++
                cursor.next()
            }
        }
        return drawn.filter { it.text.isNotEmpty() }
    }

    /** Every review of the item gone, as the work is removed. */
    fun forget(itemId: Long) =
        store.writing.withLock {
            val n = countOf(itemId)
            WriteBatch().use { batch ->
                batch.deleteRange(store.reviews, ReviewStore.itemKey(itemId), ReviewStore.afterItem(itemId))
                store.addTo(batch, ReviewStore.REVIEWS, -n.toLong())
                store.write(batch)
            }
        }

    companion object {
        /** The longest id of a review kept: what the marks of the reviews name it by. */
        private const val ID_LENGTH = 100

        /** The longest name of a review's author kept. */
        private const val AUTHOR_LENGTH = 300

        /**
         * A review as the model reads it: WHOLE, one vector — an opinion is read with what is said around it ("the NTR
         * route ruined it" and "the art is great" mean what they mean only together); a long one in windows, as the
         * texts are. Only the spacing is evened out.
         */
        fun textOf(content: String): String = content.lines().joinToString("\n") { it.trim() }.trim()
    }
}
