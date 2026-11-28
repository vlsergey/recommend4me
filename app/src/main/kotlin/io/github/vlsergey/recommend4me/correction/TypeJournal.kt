package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.work.PairWord
import io.github.vlsergey.recommend4me.work.WorkPairJournal

/**
 * THE JOURNAL OF THE WORDS ON TWO ITEMS OF ONE TYPE — of the [sources] of it —, read a page at a time chosen in the
 * database, a word by its key, the newest of pairs by the pairs' keys: never every word read to show a page.
 */
class TypeJournal internal constructor(private val journal: WorkPairJournal, private val sources: Collection<String>) {
    /** A page of the words, the newest first: [limit] of them from [offset]. */
    fun page(offset: Int, limit: Int): List<PairWord> = journal.page(sources, offset, limit)

    /** How many words there are. */
    fun count(): Int = journal.count(sources)

    /** The word [id] of the type; null of none, or of a word of another type. */
    fun word(id: Long): PairWord? =
        journal.word(id)?.takeIf { it.first.source in sources && it.second.source in sources }

    /** Of the [words], those that are the newest on their pair. */
    fun newestAmong(words: Collection<PairWord>): Set<Long> = journal.newestAmong(words)
}
