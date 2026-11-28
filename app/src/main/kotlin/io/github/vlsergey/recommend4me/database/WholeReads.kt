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
class WholeReads private constructor() {
    /** Fails unless this is what the current thread's work was given, and it runs still: [reading] reads whole. */
    fun check(reading: String) =
        check(held.get() === this) { "$reading read whole with what no running work of the queue was given" }

    /** What [read] reads, of every row of a table ([reading]), checked as [check] checks it. */
    fun <T> reading(reading: String, read: () -> T): T {
        check(reading)
        return read()
    }

    companion object {
        private val held = ThreadLocal<WholeReads?>()

        /**
         * The [body] of a work of the queue reading everything, given what reads whole for its time. The queue's alone
         * ([io.github.vlsergey.recommend4me.task.Tasks]): a call of it anywhere else fails the tests
         * (`TaskInputsTest`).
         */
        internal fun <T> given(body: (WholeReads) -> T): T =
            WholeReads().let { reads -> holding(reads) { body(reads) } }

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
