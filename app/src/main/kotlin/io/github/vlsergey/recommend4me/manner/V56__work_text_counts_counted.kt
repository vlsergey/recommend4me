package io.github.vlsergey.recommend4me.manner

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * WHAT EVERY WORK'S TEXT IS MADE OF COUNTED WITH ITS TOP (owner, 2026-12-02: "measure the share of the line breaks, the
 * spaces and the punctuation in the text, and put it in the manners"; "replace the histogram with the counters"): of
 * every content type [types], every work whose top was kept without its text's counts ([TextCounts]) — every top made
 * before — counted again of its text as the stage of the manners counts it, in one pass along the keys of every
 * source's store ([WorkTopsCount]); a work of a text or a language other than its top was made of too, as the stage
 * would. Broken off, it goes on: a top counted with its text's counts is not counted again. The tops of the authors and
 * of the series are made again of them after ([V57__group_word_tops_made_with_text_counts]). A migration of the
 * application's own code, given the files it reads, each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V56__work_text_counts_counted(private val types: List<TypeTexts>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { type ->
        WorkTopsCount { kept, made -> kept == null || kept.made != made || kept.top.text == null }
            .count(context.connection, type)
    }
}
