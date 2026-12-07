package db.dictionaries

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * A MIGRATION DONE ONCE AND NOTHING NOW, kept by its number: it made the tops of the words of every normalized work of
 * the texts of the sources' stores (2026-12-01), which the tops of every site's item replaced
 * ([V68__item_word_tops_made]).
 */
@Suppress("ClassName")
class V51__work_word_tops_made : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
