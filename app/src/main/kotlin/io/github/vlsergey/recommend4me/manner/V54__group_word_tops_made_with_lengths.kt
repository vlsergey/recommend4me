package io.github.vlsergey.recommend4me.manner

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * A MIGRATION DONE ONCE AND NOTHING NOW, kept by its number: it made the tops of every author and series again with how
 * long their words are (2026-12-02), which the counts of what their texts are made of replaced the same day
 * ([V57__group_word_tops_made_with_text_counts]).
 */
@Suppress("ClassName")
class V54__group_word_tops_made_with_lengths : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
