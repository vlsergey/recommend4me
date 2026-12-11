package db.dictionaries

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * THE LANGUAGES TOLD OF A LINE OF NAMES, TO BE TOLD AGAIN (2026-12-11). Done once and nothing now, kept by its number:
 * it read the sources' schemas without the application's layer, of no field of the language, and told nothing; what it
 * was to do [V94__work_languages_told_of_prose] does.
 */
@Suppress("ClassName")
class V93__work_languages_told_again : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
