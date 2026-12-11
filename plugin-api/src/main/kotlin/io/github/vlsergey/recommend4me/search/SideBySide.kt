package io.github.vlsergey.recommend4me.search

/**
 * THE APPLICATION'S THREADS A SEARCH PLUGIN WRITES ITS DOCUMENTS ON SIDE BY SIDE (owner, 2026-12-11: "every document
 * can be processed apart, in parallel on 16 threads"): a plugin starts no thread of its own, the application lends them
 * for the time of a call ([SearchProvider.update]).
 */
interface SideBySide {
    /** The [tasks] done side by side, every one waited for: what each gave, in their order; what one throws, thrown. */
    fun <T> run(tasks: List<() -> T>): List<T>
}
