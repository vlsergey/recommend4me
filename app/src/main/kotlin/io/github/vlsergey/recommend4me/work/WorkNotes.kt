package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.item.ItemKey

/**
 * WHAT IS KEPT OF A NORMALIZED WORK OUTSIDE THE DICTIONARIES, by its number — the notes of the AI agents on it, in a
 * database of their own (docs/tagging.md, section 2): no key refers to the work across the files, and the notes are
 * moved as a foreign key would have them, as the work's items change ([WorkMembership]).
 */
interface WorkNotes {
    /** The work [from] merged into [into]: its notes are of [into]. */
    fun merged(from: Long, into: Long)

    /** The item [key] taken out of the work to the work [to] of its own: the notes of the item go with it. */
    fun takenOut(key: ItemKey, to: Long)

    /**
     * The item [key] gone from the library: its notes go with it; of the work [work] it was of, every note when it was
     * the work's last item ([gone]).
     */
    fun forgotten(key: ItemKey, work: Long, gone: Boolean)
}
