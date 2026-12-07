package db.dictionaries

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * A MIGRATION DONE ONCE AND NOTHING NOW, kept by its number: it made the tops of every normalized author and series of
 * their works' with what their texts are made of (2026-12-02), of the tops of the normalized works the tops of every
 * site's item replaced ([V68__item_word_tops_made]): a group is made again of its works' tops as the application
 * refreshes it.
 */
@Suppress("ClassName")
class V57__group_word_tops_made_with_text_counts : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
