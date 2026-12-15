package io.github.vlsergey.recommend4me.worklist

/**
 * THE DATES OF ONE INDEX OF THE LIST, kept with its commits ([ListIndex.stages]): where its writing stands and up to
 * when its documents hold every change of the databases ([ListCursors]), the date of every stage of the tasks over the
 * works and source its works are to be done after ([StagePortions.require]), and the facts a stage tells by them (the
 * encoder the vectors were made by). Read of the last commit as the index opens.
 */
class StageTimes internal constructor(kept: Map<String, String>) {
    /** The times by their keys, milliseconds; guarded by itself. */
    private val times = HashMap(kept)

    /** The time of [what]; none when never told. */
    fun since(what: String): Long? = synchronized(times) { times[what]?.toLongOrNull() }

    /** The times of the keys beginning with [prefix], by their keys; a key of no time left out. */
    fun sinceOf(prefix: String): Map<String, Long> =
        synchronized(times) {
            times.entries
                .filter { it.key.startsWith(prefix) }
                .mapNotNull { (key, value) -> value.toLongOrNull()?.let { key to it } }
                .toMap()
        }

    /** The time of [what] is [at] ([since]), kept with the next commit of the index. */
    fun changed(what: String, at: Long) = synchronized(times) { times[what] = at.toString() }

    /** What is kept of [what] as it was told ([changed]); none when never told. */
    fun text(what: String): String? = synchronized(times) { times[what] }

    /** What is kept of [what] is [text], kept with the next commit of the index. */
    fun changed(what: String, text: String) = synchronized(times) { times[what] = text }

    /** The times of the [keys] forgotten, with the next commit of the index. */
    fun forget(vararg keys: String) = synchronized(times) { times.keys.removeAll(keys.toSet()) }

    /** The times as the data of a commit. */
    internal fun data(): Map<String, String> = synchronized(times) { HashMap(times) }
}
