package io.github.vlsergey.recommend4me.source.f95zone

/**
 * THE READING OF THE GAMES' REVIEWS, BEGUN AS THERE MAY BE SOME TO READ: as the source starts, and as a thread page is
 * written ([F95Games.fromThread]) — its header counting the reviews the queue reads ([ReviewQueue]). Shared by every
 * part of the source that writes a thread page; none before the source starts ([start]).
 */
class ReviewReading {
    @Volatile private var reviews: F95Reviews? = null

    /** The reading of the source started: the games waiting read now. */
    fun start(reviews: F95Reviews) {
        this.reviews = reviews
        reviews.begin()
    }

    /** A thread page written: the games waiting read, if they are not being read. */
    fun wanted() {
        reviews?.begin()
    }

    fun stop() {
        reviews?.stop()
    }
}
