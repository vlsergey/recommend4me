package io.github.vlsergey.recommend4me.search

/**
 * WHAT THE APPLICATION LENDS A SEARCH PLUGIN FOR THE TIME OF A WRITING ([SearchProvider.update]), and no more: its
 * threads.
 */
interface IndexWriting {
    /**
     * The [tasks] done side by side on the application's threads (owner, 2026-12-11: "every document can be processed
     * apart, in parallel on 16 threads"), every one waited for: what each gave, in their order; what one throws,
     * thrown. A plugin starts no thread of its own.
     */
    fun <T> sideBySide(tasks: List<() -> T>): List<T>
}
