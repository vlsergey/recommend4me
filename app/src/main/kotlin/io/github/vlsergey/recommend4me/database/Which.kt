package io.github.vlsergey.recommend4me.database

/**
 * WHICH ROWS A READING IS OF, IN ITS TYPE: every one of the table — read whole, by what the queue gave a work reading
 * everything or the owner granted a request ([Every], [WholeReads], [WholeGrant]) — or those of some keys ([Keys]),
 * read by them. The one way a reading of some rows or of all says which (owner, 2026-11-28: "not only that it cannot be
 * run wrong, but that the code cannot even be written wrong"): never a null of "every row", which a request could pass
 * as well as a work of the queue.
 */
sealed interface Which<out K> {
    /** Every row, read whole by what [reads]. */
    class Every(val reads: WholeReads) : Which<Nothing>

    /** The rows of the [keys] alone. */
    class Keys<out K>(val keys: Collection<K>) : Which<K>

    /** The keys asked, or null of every row: [reading] — what reads every row — checked of what was given. */
    fun keysOr(reading: String): Collection<K>? =
        when (this) {
            is Every -> {
                reads.check(reading)
                null
            }
            is Keys -> keys
        }

    companion object {
        /** The rows of the [keys] alone. */
        fun <K> of(keys: Collection<K>): Which<K> = Keys(keys)

        /** Every row, read whole by what [reads]. */
        fun every(reads: WholeReads): Which<Nothing> = Every(reads)
    }
}
