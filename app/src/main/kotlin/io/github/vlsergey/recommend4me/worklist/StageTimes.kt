package io.github.vlsergey.recommend4me.worklist

import java.time.Instant

/**
 * THE DATES OF ONE INDEX OF THE LIST, kept with its commits ([ListIndex.stages]): the date of every stage of the tasks
 * over the works and source its works are to be done after ([StagePortions.require]), up to when a stage's values are
 * current, and the facts a stage tells by a word (the encoder the vectors were made by). Read of the last commit as the
 * index opens.
 */
class StageTimes internal constructor(kept: List<Mark>) {
    /** A mark as kept: its name, and a date or a word. */
    class Mark(val name: String, val dated: Instant?, val text: String?)

    /** The dates by their keys; guarded by itself. */
    private val dates = HashMap<String, Instant>()

    /** The words by their keys; guarded by [dates]. */
    private val texts = HashMap<String, String>()

    init {
        kept.forEach { m ->
            m.dated?.let { dates[m.name] = it }
            m.text?.let { texts[m.name] = it }
        }
    }

    /** The date of [what]; none when never told. */
    fun since(what: String): Instant? = synchronized(dates) { dates[what] }

    /** The dates of the keys beginning with [prefix], by their keys. */
    fun sinceOf(prefix: String): Map<String, Instant> =
        synchronized(dates) { dates.filterKeys { it.startsWith(prefix) } }

    /** The date of [what] is [at] ([since]), kept with the next commit of the index. */
    fun changed(what: String, at: Instant) = synchronized(dates) { dates[what] = at }

    /** The word kept of [what] as it was told ([changed]); none when never told. */
    fun text(what: String): String? = synchronized(dates) { texts[what] }

    /** The word kept of [what] is [text], kept with the next commit of the index. */
    fun changed(what: String, text: String) = synchronized(dates) { texts[what] = text }

    /** The marks as the data of a commit. */
    internal fun data(): List<Mark> =
        synchronized(dates) {
            dates.map { (name, at) -> Mark(name, at, null) } + texts.map { (name, text) -> Mark(name, null, text) }
        }
}
