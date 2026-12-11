package db.dictionaries

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * THE LANGUAGES OF THE WORKS WRITTEN BEFORE THE APPLICATION TOLD THEM, TO BE TOLD (2026-12-11). Done once and nothing
 * now, kept by its number: it read the sources' schemas without the application's layer, of no field of the language,
 * and told nothing; what it was to do [V94__work_languages_told_of_prose] does.
 */
@Suppress("ClassName")
class V92__work_languages_told : BaseJavaMigration() {
    override fun migrate(context: Context) = Unit
}
