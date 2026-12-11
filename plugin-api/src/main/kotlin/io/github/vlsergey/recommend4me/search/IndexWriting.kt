package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey

/**
 * WHAT THE APPLICATION LENDS A SEARCH PLUGIN FOR THE TIME OF A WRITING ([SearchProvider.update]), and no more: its
 * threads, and an ear for what the plugin learnt of the works' texts as it wrote them.
 */
interface IndexWriting {
    /**
     * The [tasks] done side by side on the application's threads (owner, 2026-12-11: "every document can be processed
     * apart, in parallel on 16 threads"), every one waited for: what each gave, in their order; what one throws,
     * thrown. A plugin starts no thread of its own.
     */
    fun <T> sideBySide(tasks: List<() -> T>): List<T>

    /**
     * The [languages] (ISO 639-1) the texts of the works of the items are written in, as [saidBy] — "<plugin>/<model>"
     * — told them of the whole of each work's text (owner, 2026-12-11: "the language of a work is told automatically at
     * once of the whole work… written, if it differs, into the work's language, and indexed so"): answered on the
     * work's field of the language its texts are in, as an agent answers, where it says another; the owner's word left
     * as it is.
     */
    fun told(languages: Map<ItemKey, String>, saidBy: String)
}
