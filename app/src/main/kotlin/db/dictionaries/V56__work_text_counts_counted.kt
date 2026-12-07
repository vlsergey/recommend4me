package db.dictionaries

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * A MIGRATION DONE ONCE AND NOTHING NOW, kept by its number: it counted what every normalized work's text is made of
 * with its top (2026-12-02), which the tops of every site's item, counted with theirs, replaced
 * ([V68__item_word_tops_made]).
 */
@Suppress("ClassName")
class V56__work_text_counts_counted : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
