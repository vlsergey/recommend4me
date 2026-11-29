package io.github.vlsergey.recommend4me.database

/**
 * THE ONE THING A READING OF A WHOLE TABLE ASKS FOR (owner, 2026-11-28: "the rule must be in the interfaces: not only
 * that it cannot be run wrong, but that the code cannot even be written wrong"): every reading of every row of a big
 * table — every item, every value of a facet, every name of one, every binding of the sites' tags and fandoms, every
 * answer of a source, every text and vector — takes it as its argument, and only the queue gives it: to the body of a
 * work of a [io.github.vlsergey.recommend4me.task.WholeKind] — a model fitted, what the user asked of everything — for
 * the body's time. A work taking what it is to do by dates or by keys
 * ([io.github.vlsergey.recommend4me.task.KeyedKind]), a request of the browser, a work's card, a listener: none has
 * one, and a whole reading is not written there. A screen reads a page chosen in the database, its order and its limit
 * in SQL.
 *
 * Held by its body alone: one kept past it, or handed to another thread, fails at its first use ([check]).
 */
class WholeReads private constructor(private val by: String) {
    /** Fails unless this is what the current thread's work was given, and it runs still: [reading] reads whole. */
    fun check(reading: String) =
        check(held.get() === this) { "$reading read whole with what no running work of the queue was given" }

    /** What [read] reads, of every row of a table ([reading]), checked as [check] checks it. */
    fun <T> reading(reading: String, read: () -> T): T {
        check(reading)
        return read()
    }

    override fun toString() = "what reads whole, given to $by"

    companion object {
        private val held = ThreadLocal<WholeReads?>()

        /**
         * The [body] of a work of the queue reading everything, given what reads whole for its time. The queue's alone
         * ([io.github.vlsergey.recommend4me.task.Tasks]): a call of it anywhere else fails the tests
         * (`TaskInputsTest`).
         */
        internal fun <T> given(body: (WholeReads) -> T): T =
            WholeReads("a work of the queue").let { reads -> holding(reads) { body(reads) } }

        /**
         * The [body] of a request the owner let read everything — one [grant] of [WholeGrant], each of the owner's word
         * —, given what reads whole for its time, on its thread. A request of none is given none: a whole reading is
         * not written there.
         */
        fun <T> granted(grant: WholeGrant, body: (WholeReads) -> T): T =
            WholeReads(grant.name).let { reads -> holding(reads) { body(reads) } }

        /**
         * The [body] of a work of the queue taking what it is to do by dates or by keys: what a work around it was
         * given reads nothing whole within it. The queue's alone, as [given].
         */
        internal fun <T> withheld(body: () -> T): T = holding(null, body)

        private fun <T> holding(reads: WholeReads?, body: () -> T): T {
            val outer = held.get()
            held.set(reads)
            try {
                return body()
            } finally {
                held.set(outer)
            }
        }
    }
}

/**
 * THE REQUESTS THE OWNER LET READ A WHOLE TABLE, each of the owner's word: the one way a request of the browser is
 * given [WholeReads] ([WholeReads.granted]). A new one is a value here, seen in the diff, never a reading of everything
 * slipped into a request.
 */
enum class WholeGrant {
    /**
     * The search by meaning: every full-text vector of every window of the type read in one pass of its store a search
     * — no graph and no index of them (2026-11-25: a graph of Lucene's was minutes of random reads a search); the
     * nearest of a line typed worked out of every vector on the fly (owner, 2026-11-28).
     */
    SEARCH_BY_MEANING,

    /**
     * The universes and the tags likest one by meaning, and the nearest of a text typed: worked out of every one's
     * vector on the fly (owner, 2026-11-28: "the k nearest of the universes and the tags we compute on the fly for now
     * — the nearest of a text typed too, and there it cannot be otherwise").
     */
    SIMILAR_BY_MEANING,

    /**
     * The screen of the marking: the model of a field run over every open work (owner, 2026-11-28: "rare manual work.
     * No cache is needed").
     */
    MARKING,
}
