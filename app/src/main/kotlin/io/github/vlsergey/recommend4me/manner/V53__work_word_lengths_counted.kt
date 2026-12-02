package io.github.vlsergey.recommend4me.manner

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * A MIGRATION DONE ONCE AND NOTHING NOW, kept by its number: it counted how long the words of every work's text are
 * with its top (2026-12-02), which the counts of what the text is made of replaced the same day
 * ([V56__work_text_counts_counted]).
 */
@Suppress("ClassName")
class V53__work_word_lengths_counted : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
